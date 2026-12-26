package com.splitledger.app;

import android.os.Handler;
import android.os.Looper;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.*;
import com.google.firebase.firestore.*;
import org.json.*;
import java.text.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Firebase adapter for authentication, account security, and Firestore transactions.
 * All network operations execute off the UI thread.
 * Primary identity is always Firebase Auth UID — never email alone.
 */
final class FirebaseApi {
    interface Callback { void done(JSONObject data, String error, int status); }
    private final FirebaseAuth auth = FirebaseAuth.getInstance();
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<ListenerRegistration> listeners = new ArrayList<>();
    private FirebaseAuth.AuthStateListener authStateListener;
    private String watchedUid = "";
    private static boolean settingsConfigured;

    FirebaseApi() {
        synchronized (FirebaseApi.class) {
            if (!settingsConfigured) {
                db.setFirestoreSettings(new FirebaseFirestoreSettings.Builder().setPersistenceEnabled(false).build());
                settingsConfigured = true;
            }
        }
    }

    boolean authenticated() {
        FirebaseUser u = auth.getCurrentUser();
        return u != null && u.isEmailVerified();
    }

    String uid() {
        FirebaseUser u = auth.getCurrentUser();
        return u == null ? "" : u.getUid();
    }

    String pendingEmail() {
        FirebaseUser u = auth.getCurrentUser();
        return u != null && !u.isEmailVerified() && u.getEmail() != null ? u.getEmail() : "";
    }

    boolean hasPasswordProvider() {
        FirebaseUser u = auth.getCurrentUser();
        if (u == null) return false;
        for (UserInfo info : u.getProviderData()) {
            if (EmailAuthProvider.PROVIDER_ID.equals(info.getProviderId())) return true;
        }
        return false;
    }

    boolean hasGoogleProvider() {
        FirebaseUser u = auth.getCurrentUser();
        if (u == null) return false;
        for (UserInfo info : u.getProviderData()) {
            if (GoogleAuthProvider.PROVIDER_ID.equals(info.getProviderId())) return true;
        }
        return false;
    }

    String providersLabel() {
        List<String> list = new ArrayList<>();
        if (hasPasswordProvider()) list.add("Email/Password");
        if (hasGoogleProvider()) list.add("Google");
        return list.isEmpty() ? "Firebase Auth" : android.text.TextUtils.join(" · ", list);
    }

    void listenAuthState(Runnable onSignedOut) {
        if (authStateListener != null) auth.removeAuthStateListener(authStateListener);
        authStateListener = firebaseAuth -> {
            if (firebaseAuth.getCurrentUser() == null && !watchedUid.isEmpty()) {
                stopWatching();
                main.post(onSignedOut);
            }
        };
        auth.addAuthStateListener(authStateListener);
    }

    private FirebaseUser user() {
        FirebaseUser u = auth.getCurrentUser();
        if (u == null || !u.isEmailVerified() || u.getEmail() == null) {
            throw new IllegalArgumentException("Verify your email and sign in first.");
        }
        return u;
    }

    private static <T> T waitFor(Task<T> task) throws Exception { return Tasks.await(task, 35, TimeUnit.SECONDS); }
    private static Map<String, Object> map(Object... values) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < values.length; i += 2) m.put((String) values[i], values[i + 1]);
        return m;
    }
    private static String text(String value, String label, int max) {
        String v = value == null ? "" : value.trim();
        if (v.isEmpty() || v.length() > max) throw new IllegalArgumentException("Enter a valid " + label + ".");
        return v;
    }
    private static String email(String value) { return AuthSecurity.normalizeEmail(value); }
    private static String id(JSONObject body) { return body.optString("requestId", UUID.randomUUID().toString().replace("-", "")); }
    private static List<String> strings(JSONArray a) {
        List<String> r = new ArrayList<>();
        if (a != null) for (int i = 0; i < a.length(); i++) r.add(a.optString(i));
        return r;
    }
    @SuppressWarnings("unchecked") private static List<String> members(DocumentSnapshot g) {
        List<String> list = (List<String>) g.get("memberIds");
        return list == null ? Collections.emptyList() : list;
    }
    private static String iso(Timestamp t) {
        if (t == null) return "";
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(t.toDate());
    }
    private static JSONObject json(Map<String, Object> values) throws JSONException {
        JSONObject out = new JSONObject();
        if (values != null) for (Map.Entry<String, Object> entry : values.entrySet()) out.put(entry.getKey(), jsonValue(entry.getValue()));
        return out;
    }
    @SuppressWarnings("unchecked") private static Object jsonValue(Object value) throws JSONException {
        if (value instanceof Timestamp) return iso((Timestamp) value);
        if (value instanceof Map) return json((Map<String, Object>) value);
        if (value instanceof List) { JSONArray a = new JSONArray(); for (Object v : (List<?>) value) a.put(jsonValue(v)); return a; }
        return value == null ? JSONObject.NULL : value;
    }
    private static JSONObject json(DocumentSnapshot doc) throws JSONException {
        JSONObject r = json(doc.getData());
        r.put("id", doc.getId());
        return r;
    }

    private Map<String, Object> profile() {
        FirebaseUser u = user();
        String mail = u.getEmail().toLowerCase(Locale.ROOT);
        String rawName = u.getDisplayName();
        String displayName = (rawName == null || rawName.trim().isEmpty()) ? mail.split("@")[0] : rawName.trim();
        if (displayName.length() > AuthSecurity.MAX_NAME_LENGTH) displayName = displayName.substring(0, AuthSecurity.MAX_NAME_LENGTH);
        return map("id", u.getUid(), "name", displayName, "email", mail);
    }

    /** Best-effort private /users/{uid} sync (never blocks core flow on older deployed rules). */
    private void syncPrivateUserDoc() {
        try {
            if (!authenticated()) return;
            Map<String, Object> p = profile();
            p.put("updatedAt", FieldValue.serverTimestamp());
            waitFor(db.collection("users").document(uid()).set(p));
        } catch (Exception ignored) {
            // Older deployed rules without /users/{uid} remain fully compatible.
        }
    }

    private DocumentSnapshot group(String id) throws Exception {
        DocumentSnapshot g = waitFor(db.collection("groups").document(id).get(Source.SERVER));
        if (!g.exists() || !members(g).contains(user().getUid())) {
            throw new IllegalArgumentException("Group not found. Refresh your groups.");
        }
        return g;
    }

    void watch(Runnable changed) {
        if (!authenticated() || watchedUid.equals(uid())) return;
        stopWatching();
        watchedUid = uid();
        listeners.add(db.collection("groups").whereArrayContains("memberIds", uid()).addSnapshotListener((s, e) -> {
            if (e == null) changed.run(); else stopWatching();
        }));
        listeners.add(db.collection("invites").whereEqualTo("email", user().getEmail().toLowerCase(Locale.ROOT)).addSnapshotListener((s, e) -> {
            if (e == null) changed.run(); else stopWatching();
        }));
        listeners.add(db.collection("invites").whereEqualTo("createdBy", uid()).addSnapshotListener((s, e) -> {
            if (e == null) changed.run(); else stopWatching();
        }));
    }

    void stopWatching() {
        for (ListenerRegistration l : listeners) l.remove();
        listeners.clear();
        watchedUid = "";
    }

    void request(String method, String path, JSONObject body, Callback callback) {
        worker.execute(() -> {
            JSONObject result = null;
            String error = null;
            int status = 200;
            try {
                result = route(method, path, body == null ? new JSONObject() : body);
            } catch (Exception raw) {
                Throwable cause = raw;
                while (cause instanceof ExecutionException && cause.getCause() != null) cause = cause.getCause();
                status = 400;
                error = cause.getMessage() == null ? "Unable to complete this request." : cause.getMessage();
                if (cause instanceof FirebaseFirestoreException) {
                    FirebaseFirestoreException e = (FirebaseFirestoreException) cause;
                    if (e.getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        error = "Database access denied. Verify your email and publish the latest Firestore rules in Firebase Console.";
                    } else if (e.getCode() == FirebaseFirestoreException.Code.NOT_FOUND) {
                        error = "Firestore is not ready. Create the default Firestore database in Firebase Console.";
                    } else if (e.getCode() == FirebaseFirestoreException.Code.UNAVAILABLE) {
                        error = "Could not reach Firebase. Check your internet connection and try Refresh.";
                    }
                }
                if (cause instanceof FirebaseAuthException) {
                    String code = ((FirebaseAuthException) cause).getErrorCode();
                    error = AuthSecurity.friendlyAuthError(code, error);
                } else if (cause instanceof com.google.firebase.FirebaseNetworkException) {
                    error = "Network error. Check your internet connection and try again.";
                } else if (cause instanceof com.google.firebase.FirebaseTooManyRequestsException) {
                    error = "Too many attempts right now. Wait a minute and try again.";
                }
                if (cause instanceof TimeoutException) {
                    error = "Firebase took too long to respond. Refresh before retrying to check whether your change was saved.";
                }
            }
            JSONObject data = result;
            String failure = error;
            int code = status;
            main.post(() -> callback.done(data, failure, code));
        });
    }

    private JSONObject route(String method, String path, JSONObject body) throws Exception {
        if (path.equals("/auth/signup")) {
            String address = email(body.optString("email"));
            String name = AuthSecurity.sanitizeName(body.optString("name"));
            String password = body.optString("password");
            AuthSecurity.validateNewPassword(password);
            FirebaseUser u = waitFor(auth.createUserWithEmailAndPassword(address, password)).getUser();
            if (u == null) throw new IllegalArgumentException("Could not create account. Please try again.");
            waitFor(u.updateProfile(new UserProfileChangeRequest.Builder().setDisplayName(name).build()));
            waitFor(u.sendEmailVerification());
            return new JSONObject().put("verified", false);
        }
        if (path.equals("/auth/signin")) {
            String address = email(body.optString("email"));
            String password = body.optString("password");
            if (password.isEmpty()) throw new IllegalArgumentException("Enter your password.");
            FirebaseUser u = waitFor(auth.signInWithEmailAndPassword(address, password)).getUser();
            if (u != null && u.isEmailVerified()) syncPrivateUserDoc();
            return new JSONObject().put("verified", u != null && u.isEmailVerified());
        }
        if (path.equals("/auth/google")) {
            String idToken = body.optString("idToken");
            if (idToken.isEmpty()) throw new IllegalArgumentException("Google Sign-In did not return a valid token.");
            AuthCredential cred = GoogleAuthProvider.getCredential(idToken, null);
            FirebaseUser u = waitFor(auth.signInWithCredential(cred)).getUser();
            if (u == null) throw new IllegalArgumentException("Google Sign-In failed. Please try again.");
            if (!u.isEmailVerified()) {
                waitFor(u.sendEmailVerification());
                return new JSONObject().put("verified", false);
            }
            syncPrivateUserDoc();
            return new JSONObject().put("verified", true);
        }
        if (path.equals("/auth/reset")) {
            waitFor(auth.sendPasswordResetEmail(email(body.optString("email"))));
            return new JSONObject();
        }
        if (path.equals("/auth/resend")) {
            if (auth.getCurrentUser() == null) throw new IllegalArgumentException("Sign in first.");
            waitFor(auth.getCurrentUser().sendEmailVerification());
            return new JSONObject();
        }
        if (path.equals("/auth/verify")) {
            if (auth.getCurrentUser() == null) throw new IllegalArgumentException("Sign in first.");
            waitFor(auth.getCurrentUser().reload());
            waitFor(auth.getCurrentUser().getIdToken(true));
            if (!authenticated()) {
                throw new IllegalArgumentException("Your email is not verified yet. Open the link in your inbox, then try again.");
            }
            syncPrivateUserDoc();
            return new JSONObject();
        }
        if (path.equals("/auth/logout")) {
            String old = uid();
            stopWatching();
            auth.signOut();
            NotificationCenter.signedOut(com.google.firebase.FirebaseApp.getInstance().getApplicationContext(), old);
            return new JSONObject();
        }
        FirebaseUser current = user();
        if (path.equals("/auth/profile")) {
            String newName = AuthSecurity.sanitizeName(body.optString("name"));
            waitFor(current.updateProfile(new UserProfileChangeRequest.Builder().setDisplayName(newName).build()));
            waitFor(current.reload());
            syncPrivateUserDoc();
            // Propagate own display name to each group's memberProfiles.<uid> slot (strictly scoped by rules).
            Map<String, Object> updatedProfile = profile();
            String myUid = uid();
            for (DocumentSnapshot g : waitFor(db.collection("groups").whereArrayContains("memberIds", myUid).get(Source.SERVER)).getDocuments()) {
                try {
                    waitFor(db.runTransaction(tx -> {
                        DocumentSnapshot snap = tx.get(g.getReference());
                        if (!snap.exists() || !members(snap).contains(myUid)) return null;
                        tx.update(g.getReference(),
                                FieldPath.of("memberProfiles", myUid), updatedProfile,
                                FieldPath.of("revision"), FieldValue.increment(1),
                                FieldPath.of("updatedAt"), FieldValue.serverTimestamp());
                        return null;
                    }));
                } catch (Exception ignored) {
                    // Skip gracefully if older Firestore rules don't allow updatesOwnProfile yet.
                }
            }
            return new JSONObject().put("name", newName);
        }
        if (path.equals("/auth/password")) {
            if (!hasPasswordProvider()) {
                throw new IllegalArgumentException("Your account signs in with Google. Manage your password in your Google account.");
            }
            String currentPw = body.optString("currentPassword");
            String nextPw = body.optString("newPassword");
            if (currentPw.isEmpty()) throw new IllegalArgumentException("Enter your current password.");
            AuthSecurity.validateNewPassword(nextPw);
            if (currentPw.equals(nextPw)) throw new IllegalArgumentException("Choose a different password from your current one.");
            AuthCredential cred = EmailAuthProvider.getCredential(current.getEmail(), currentPw);
            waitFor(current.reauthenticate(cred));
            waitFor(current.updatePassword(nextPw));
            return new JSONObject();
        }
        if (path.equals("/auth/delete")) {
            String myUid = uid();
            if (hasPasswordProvider()) {
                String currentPw = body.optString("currentPassword");
                if (currentPw.isEmpty()) throw new IllegalArgumentException("Enter your current password to confirm deletion.");
                AuthCredential cred = EmailAuthProvider.getCredential(current.getEmail(), currentPw);
                waitFor(current.reauthenticate(cred));
            } else {
                String idToken = body.optString("idToken");
                if (idToken.isEmpty()) throw new IllegalArgumentException("Re-verify with Google to confirm account deletion.");
                waitFor(current.reauthenticate(GoogleAuthProvider.getCredential(idToken, null)));
            }
            try { waitFor(db.collection("users").document(myUid).delete()); } catch (Exception ignored) {}
            stopWatching();
            waitFor(current.delete());
            NotificationCenter.signedOut(com.google.firebase.FirebaseApp.getInstance().getApplicationContext(), myUid);
            return new JSONObject();
        }
        if (path.equals("/state")) return state();
        if (path.equals("/history")) return history();
        if (path.equals("/groups")) return createGroup(body);
        String[] p = path.split("/");
        if (p.length == 4 && p[1].equals("groups")) {
            if (p[3].equals("invites")) return invite(p[2], body);
            if (p[3].equals("expenses")) return expense(p[2], body, false);
            if (p[3].equals("settle")) return expense(p[2], body, true);
        }
        if (p.length == 4 && p[1].equals("invites")) return respond(p[2], p[3]);
        if (p.length == 6 && p[1].equals("groups") && p[3].equals("trash") && p[5].equals("restore")) return restoreExpense(p[2], p[4]);
        if (p.length == 5 && p[1].equals("groups") && p[3].equals("expenses") && method.equals("DELETE")) return deleteExpense(p[2], p[4]);
        throw new IllegalArgumentException("Unknown operation.");
    }

    private JSONObject createGroup(JSONObject body) throws Exception {
        String name = text(body.optString("name"), "group name", 80), currency = body.optString("currency", "INR");
        if (!Arrays.asList("INR", "USD", "EUR", "GBP", "CAD", "AUD", "SGD").contains(currency)) {
            throw new IllegalArgumentException("Choose a supported currency.");
        }
        DocumentReference ref = db.collection("groups").document(id(body));
        Map<String, Object> data = map("name", name, "currency", currency, "ownerId", uid(),
                "memberIds", Collections.singletonList(uid()), "memberProfiles", map(uid(), profile()),
                "revision", 0L, "lastInviteId", "",
                "createdAt", FieldValue.serverTimestamp(), "updatedAt", FieldValue.serverTimestamp());
        waitFor(db.runTransaction(tx -> {
            DocumentSnapshot old = tx.get(ref);
            if (!old.exists()) tx.set(ref, data);
            else if (!members(old).contains(uid())) throw new IllegalArgumentException("Group is unavailable.");
            return null;
        }));
        return new JSONObject().put("id", ref.getId());
    }

    private boolean webInvitesReady() {
        java.net.HttpURLConnection connection = null;
        try {
            connection = (java.net.HttpURLConnection) new java.net.URL(InviteLinks.BASE + "/invite-config.json").openConnection();
            connection.setConnectTimeout(3000);
            connection.setReadTimeout(3000);
            connection.setInstanceFollowRedirects(false);
            if (connection.getResponseCode() != 200) return false;
            try (java.io.InputStream in = connection.getInputStream(); java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
                byte[] buffer = new byte[512];
                int count;
                while ((count = in.read(buffer)) != -1) { out.write(buffer, 0, count); if (out.size() > 4096) return false; }
                JSONObject config = new JSONObject(out.toString("UTF-8"));
                String expectedProject = BuildConfig.FIREBASE_PROJECT_ID;
                return (expectedProject.isEmpty() || expectedProject.equals(config.optString("projectId")))
                        && config.optBoolean("supportsInviteLinks")
                        && config.optString("apkVersion").length() > 0;
            }
        } catch (Exception ignored) {
            return false;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private JSONObject invite(String groupId, JSONObject body) throws Exception {
        DocumentSnapshot group = group(groupId);
        String address = email(body.optString("email"));
        if (members(group).size() >= 7) throw new IllegalArgumentException("This personal group already has seven members.");
        @SuppressWarnings("unchecked") Map<String, Map<String, Object>> profiles = (Map<String, Map<String, Object>>) group.get("memberProfiles");
        if (profiles != null) {
            for (Map<String, Object> p : profiles.values()) {
                if (address.equals(p.get("email"))) throw new IllegalArgumentException("This person is already a member.");
            }
        }
        DocumentReference ref = db.collection("invites").document(id(body));
        Map<String, Object> data = map("groupId", groupId, "groupName", group.getString("name"),
                "email", address, "createdBy", uid(), "status", "pending",
                "createdAt", FieldValue.serverTimestamp(), "updatedAt", FieldValue.serverTimestamp(),
                "expiresAt", new Timestamp(new Date(System.currentTimeMillis() + 7L * 86400000)), "acceptedBy", "");
        waitFor(db.runTransaction(tx -> {
            DocumentSnapshot old = tx.get(ref);
            if (!old.exists()) tx.set(ref, data);
            else {
                if (!uid().equals(old.getString("createdBy")) || !address.equals(old.getString("email")) || !"pending".equals(old.getString("status"))) {
                    throw new IllegalArgumentException("Create a new invitation instead.");
                }
                tx.update(ref, map("expiresAt", data.get("expiresAt"), "updatedAt", FieldValue.serverTimestamp()));
            }
            return null;
        }));
        return new JSONObject().put("id", ref.getId()).put("email", address).put("groupName", group.getString("name")).put("webReady", webInvitesReady());
    }

    private JSONObject respond(String inviteId, String action) throws Exception {
        DocumentReference ref = db.collection("invites").document(inviteId);
        Map<String, Object> myProfile = profile();
        String myUid = uid();
        waitFor(db.runTransaction(tx -> {
            DocumentSnapshot i = tx.get(ref);
            if (!i.exists() || !"pending".equals(i.getString("status"))) throw new IllegalArgumentException("Invitation already handled.");
            if (i.getTimestamp("expiresAt").toDate().before(new Date())) throw new IllegalArgumentException("Invitation expired. Ask for a new invitation.");
            if (action.equals("cancel")) {
                if (!myUid.equals(i.getString("createdBy"))) throw new IllegalArgumentException("Only the sender can cancel.");
                tx.update(ref, map("status", "cancelled", "updatedAt", FieldValue.serverTimestamp()));
            } else {
                if (!user().getEmail().equalsIgnoreCase(i.getString("email"))) {
                    throw new IllegalArgumentException("Sign in with the invited email address.");
                }
                if (!action.equals("accept") && !action.equals("decline")) throw new IllegalArgumentException("Invalid invitation action.");
                tx.update(ref, map("status", action.equals("accept") ? "accepted" : "declined",
                        "acceptedBy", action.equals("accept") ? myUid : "",
                        "updatedAt", FieldValue.serverTimestamp()));
                if (action.equals("accept")) {
                    DocumentReference g = db.collection("groups").document(i.getString("groupId"));
                    tx.update(g, FieldPath.of("memberIds"), FieldValue.arrayUnion(myUid),
                            FieldPath.of("lastInviteId"), inviteId, FieldPath.of("revision"), FieldValue.increment(1),
                            FieldPath.of("updatedAt"), FieldValue.serverTimestamp(),
                            FieldPath.of("memberProfiles", myUid), myProfile);
                }
            }
            return null;
        }));
        return new JSONObject();
    }

    private static Map<String, Long> balances(DocumentSnapshot group, List<DocumentSnapshot> expenses) {
        Map<String, Long> result = new LinkedHashMap<>();
        for (String id : members(group)) result.put(id, 0L);
        for (DocumentSnapshot e : expenses) {
            @SuppressWarnings("unchecked") List<Map<String, Object>> splits = (List<Map<String, Object>>) e.get("splits");
            if (splits == null) continue;
            for (Map<String, Object> s : splits) {
                String id = (String) s.get("userId");
                result.put(id, result.getOrDefault(id, 0L) + ((Number) s.get("paid")).longValue() - ((Number) s.get("owed")).longValue());
            }
        }
        return result;
    }

    private JSONObject expense(String groupId, JSONObject body, boolean payment) throws Exception {
        DocumentSnapshot before = group(groupId);
        List<String> memberIds = members(before);
        long cents = LedgerMath.amount(body.optString("amount"));
        List<Map<String, Object>> splits = new ArrayList<>();
        String description, mode, date;
        List<String> personIds;
        if (payment) {
            String to = body.optString("to");
            List<DocumentSnapshot> entries = waitFor(before.getReference().collection("expenses").get(Source.SERVER)).getDocuments();
            long allowed = 0;
            for (LedgerMath.Debt debt : LedgerMath.debts(balances(before, entries))) {
                if (debt.from.equals(uid()) && debt.to.equals(to)) allowed = debt.cents;
            }
            if (cents > allowed) throw new IllegalArgumentException("Payment exceeds the current suggested debt. Refresh balances.");
            splits.add(map("userId", uid(), "paid", cents, "owed", 0L));
            splits.add(map("userId", to, "paid", 0L, "owed", cents));
            personIds = Arrays.asList(uid(), to);
            description = "Settlement";
            mode = "payment";
            date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        } else {
            description = text(body.optString("description"), "description", 120);
            mode = body.optString("mode", "equal");
            date = body.optString("date");
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            f.setLenient(false);
            ParsePosition pos = new ParsePosition(0);
            if (!date.matches("\\d{4}-\\d{2}-\\d{2}") || f.parse(date, pos) == null || pos.getIndex() != date.length()) {
                throw new IllegalArgumentException("Enter a valid date (YYYY-MM-DD).");
            }
            List<String> participants = strings(body.optJSONArray("participants"));
            String payer = body.optString("payerId");
            if (!memberIds.containsAll(participants) || !memberIds.contains(payer)) {
                throw new IllegalArgumentException("Choose members of this group.");
            }
            long[] owed = LedgerMath.split(cents, participants, mode, strings(body.optJSONArray("values")));
            personIds = new ArrayList<>(participants);
            for (int i = 0; i < participants.size(); i++) {
                String person = participants.get(i);
                splits.add(map("userId", person, "paid", person.equals(payer) ? cents : 0L, "owed", owed[i]));
            }
            if (!participants.contains(payer)) {
                personIds.add(payer);
                splits.add(map("userId", payer, "paid", cents, "owed", 0L));
            }
        }
        DocumentReference ref = before.getReference().collection("expenses").document(id(body));
        Map<String, Object> data = map("groupId", groupId, "createdBy", uid(), "description", description,
                "cents", cents, "currency", before.getString("currency"), "date", date,
                "mode", mode, "personIds", personIds, "splits", splits,
                "createdAt", FieldValue.serverTimestamp());
        waitFor(db.runTransaction(tx -> {
            DocumentSnapshot g = tx.get(before.getReference()), existing = tx.get(ref);
            if (existing.exists()) return null;
            if (!Objects.equals(g.getLong("revision"), before.getLong("revision"))) {
                throw new IllegalArgumentException("The group changed. Refresh balances and try again.");
            }
            tx.set(ref, data);
            tx.update(g.getReference(), map("revision", FieldValue.increment(1), "updatedAt", FieldValue.serverTimestamp()));
            return null;
        }));
        return new JSONObject().put("id", ref.getId());
    }

    private JSONObject deleteExpense(String groupId, String expenseId) throws Exception {
        DocumentReference group = db.collection("groups").document(groupId);
        DocumentReference ref = group.collection("expenses").document(expenseId);
        DocumentReference trash = group.collection("trash").document(expenseId);
        waitFor(db.runTransaction(tx -> {
            DocumentSnapshot g = tx.get(group), e = tx.get(ref), backup = tx.get(trash);
            if (!members(g).contains(uid())) throw new IllegalArgumentException("Group not found.");
            if (!e.exists()) {
                if (backup.exists()) return null;
                throw new IllegalArgumentException("This entry was already removed and has no recovery copy.");
            }
            if (!RecoveryPolicy.authorized(uid(), e.getString("createdBy"), g.getString("ownerId"))) {
                throw new IllegalArgumentException("Only the creator or group owner can delete this entry.");
            }
            if (backup.exists()) throw new IllegalArgumentException("A recovery copy already exists. Refresh history first.");
            tx.set(trash, map("expense", e.getData(), "deletedAt", FieldValue.serverTimestamp(), "deletedBy", uid()));
            tx.delete(ref);
            tx.update(group, map("revision", FieldValue.increment(1), "updatedAt", FieldValue.serverTimestamp()));
            return null;
        }));
        return new JSONObject();
    }

    private JSONObject restoreExpense(String groupId, String expenseId) throws Exception {
        DocumentReference group = db.collection("groups").document(groupId);
        DocumentReference ref = group.collection("expenses").document(expenseId);
        DocumentReference trash = group.collection("trash").document(expenseId);
        waitFor(db.runTransaction(tx -> {
            DocumentSnapshot g = tx.get(group), e = tx.get(ref), backup = tx.get(trash);
            if (!members(g).contains(uid())) throw new IllegalArgumentException("Group not found.");
            if (!backup.exists()) {
                if (e.exists() && RecoveryPolicy.authorized(uid(), e.getString("createdBy"), g.getString("ownerId"))) return null;
                throw new IllegalArgumentException("This entry has no recoverable deletion.");
            }
            @SuppressWarnings("unchecked") Map<String, Object> original = (Map<String, Object>) backup.get("expense");
            if (!RecoveryPolicy.authorized(uid(), (String) original.get("createdBy"), g.getString("ownerId"))) {
                throw new IllegalArgumentException("Only the entry creator or group owner can restore it.");
            }
            if (!RecoveryPolicy.available(backup.getTimestamp("deletedAt").toDate().getTime(), System.currentTimeMillis())) {
                throw new IllegalArgumentException("The 30-day recovery window has expired.");
            }
            if (e.exists()) throw new IllegalArgumentException("An active entry already uses this ID. Nothing was overwritten.");
            tx.set(ref, original);
            tx.delete(trash);
            tx.update(group, map("revision", FieldValue.increment(1), "updatedAt", FieldValue.serverTimestamp()));
            return null;
        }));
        return new JSONObject();
    }

    private JSONObject history() throws Exception {
        JSONArray trash = new JSONArray();
        boolean available = true;
        for (DocumentSnapshot g : waitFor(db.collection("groups").whereArrayContains("memberIds", uid()).get(Source.SERVER)).getDocuments()) {
            try {
                for (DocumentSnapshot t : waitFor(g.getReference().collection("trash").whereGreaterThan("deletedAt", new Timestamp(new Date(System.currentTimeMillis() - RecoveryPolicy.WINDOW_MILLIS))).get(Source.SERVER)).getDocuments()) {
                    JSONObject value = json(t);
                    value.put("groupId", g.getId()).put("groupName", g.getString("name")).put("deletedAtMillis", t.getTimestamp("deletedAt").toDate().getTime());
                    trash.put(value);
                }
            } catch (ExecutionException error) {
                if (error.getCause() instanceof FirebaseFirestoreException && ((FirebaseFirestoreException) error.getCause()).getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    available = false;
                    break;
                }
                throw error;
            }
        }
        List<JSONObject> sorted = new ArrayList<>();
        for (int i = 0; i < trash.length(); i++) sorted.add(trash.getJSONObject(i));
        sorted.sort((a, b) -> Long.compare(b.optLong("deletedAtMillis"), a.optLong("deletedAtMillis")));
        trash = new JSONArray();
        for (JSONObject t : sorted) trash.put(t);
        return new JSONObject().put("trash", trash).put("recoveryAvailable", available);
    }

    private JSONObject state() throws Exception {
        Map<String, JSONObject> people = new LinkedHashMap<>();
        people.put(uid(), json(profile()));
        JSONArray groups = new JSONArray(), expenses = new JSONArray(), invites = new JSONArray(), sent = new JSONArray();
        List<JSONObject> activities = new ArrayList<>();
        for (DocumentSnapshot g : waitFor(db.collection("groups").whereArrayContains("memberIds", uid()).get(Source.SERVER)).getDocuments()) {
            JSONObject group = json(g);
            @SuppressWarnings("unchecked") Map<String, Map<String, Object>> profiles = (Map<String, Map<String, Object>>) g.get("memberProfiles");
            if (profiles != null) for (Map.Entry<String, Map<String, Object>> p : profiles.entrySet()) people.put(p.getKey(), json(p.getValue()));
            List<DocumentSnapshot> entries = waitFor(g.getReference().collection("expenses").get(Source.SERVER)).getDocuments();
            Map<String, Long> balance = balances(g, entries);
            group.put("balances", new JSONObject(balance));
            JSONArray debts = new JSONArray();
            for (LedgerMath.Debt d : LedgerMath.debts(balance)) debts.put(new JSONObject().put("from", d.from).put("to", d.to).put("cents", d.cents));
            group.put("debts", debts);
            groups.put(group);
            for (DocumentSnapshot e : entries) {
                JSONObject value = json(e);
                expenses.put(value);
                String author = e.getString("createdBy");
                JSONObject person = people.get(author);
                activities.add(new JSONObject().put("summary", (person == null ? "Member" : person.optString("name")) + " added " + e.getString("description") + " in " + g.getString("name")).put("createdAt", iso(e.getTimestamp("createdAt"))));
            }
        }
        for (DocumentSnapshot i : waitFor(db.collection("invites").whereEqualTo("email", user().getEmail().toLowerCase(Locale.ROOT)).get(Source.SERVER)).getDocuments()) {
            if ("pending".equals(i.getString("status")) && i.getTimestamp("expiresAt").toDate().after(new Date())) invites.put(json(i));
        }
        for (DocumentSnapshot i : waitFor(db.collection("invites").whereEqualTo("createdBy", uid()).get(Source.SERVER)).getDocuments()) {
            JSONObject value = json(i);
            if ("pending".equals(i.getString("status")) && i.getTimestamp("expiresAt").toDate().before(new Date())) value.put("status", "expired");
            sent.put(value);
        }
        activities.sort((a, b) -> b.optString("createdAt").compareTo(a.optString("createdAt")));
        JSONArray activity = new JSONArray();
        for (int i = 0; i < Math.min(100, activities.size()); i++) activity.put(activities.get(i));
        JSONArray users = new JSONArray();
        for (JSONObject p : people.values()) users.put(p);
        List<JSONObject> sorted = new ArrayList<>();
        for (int i = 0; i < expenses.length(); i++) sorted.add(expenses.getJSONObject(i));
        sorted.sort((a, b) -> b.optString("createdAt").compareTo(a.optString("createdAt")));
        expenses = new JSONArray();
        for (JSONObject e : sorted) expenses.put(e);
        return new JSONObject().put("user", json(profile())).put("users", users).put("groups", groups).put("expenses", expenses).put("invites", invites).put("sentInvites", sent).put("activity", activity);
    }

    JSONObject notificationState(JSONObject previous) throws Exception {
        user();
        String self = uid();
        JSONArray groups = new JSONArray(), entries = new JSONArray();
        Map<String, JSONObject> oldGroups = new HashMap<>();
        JSONArray priorGroups = previous.optJSONArray("groups"), priorEntries = previous.optJSONArray("expenses");
        if (priorGroups != null) for (int i = 0; i < priorGroups.length(); i++) { JSONObject g = priorGroups.getJSONObject(i); oldGroups.put(g.getString("id"), g); }
        for (DocumentSnapshot g : waitFor(db.collection("groups").whereArrayContains("memberIds", self).get(Source.SERVER)).getDocuments()) {
            JSONObject old = oldGroups.get(g.getId());
            JSONObject compact = new JSONObject().put("id", g.getId()).put("name", g.getString("name")).put("currency", g.getString("currency")).put("revision", g.getLong("revision"));
            if (old != null && old.optLong("revision") == g.getLong("revision") && old.optJSONObject("balances") != null) {
                compact.put("balances", old.getJSONObject("balances"));
                if (priorEntries != null) for (int i = 0; i < priorEntries.length(); i++) { JSONObject e = priorEntries.getJSONObject(i); if (g.getId().equals(e.optString("groupId"))) entries.put(e); }
            } else {
                List<DocumentSnapshot> ledger = waitFor(g.getReference().collection("expenses").get(Source.SERVER)).getDocuments();
                compact.put("balances", new JSONObject().put(self, balances(g, ledger).get(self)));
                @SuppressWarnings("unchecked") Map<String, Map<String, Object>> people = (Map<String, Map<String, Object>>) g.get("memberProfiles");
                for (DocumentSnapshot e : ledger) {
                    Map<String, Object> person = people == null ? null : people.get(e.getString("createdBy"));
                    entries.put(new JSONObject().put("id", e.getId()).put("groupId", g.getId()).put("createdBy", e.getString("createdBy")).put("authorName", person == null ? "A member" : person.get("name")).put("description", e.getString("description")).put("cents", e.getLong("cents")).put("currency", g.getString("currency")).put("mode", e.getString("mode")));
                }
            }
            groups.put(compact);
        }
        return new JSONObject().put("user", new JSONObject().put("id", self)).put("groups", groups).put("expenses", entries);
    }

    void close() {
        stopWatching();
        if (authStateListener != null) {
            auth.removeAuthStateListener(authStateListener);
            authStateListener = null;
        }
        worker.shutdownNow();
    }
}
