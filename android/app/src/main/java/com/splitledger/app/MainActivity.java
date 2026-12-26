package com.splitledger.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    private int TEAL,INK,MUTED,BG,ORANGE,SURFACE,INSET,ON_PRIMARY;
    private ThemeColors colors;
    private ScrollView currentScroll;
    private ListView historyList;
    private LedgerHistoryAdapter historyAdapter;
    private TextView historyEmpty;
    private JSONObject recoveryHistory=new JSONObject();
    private String historyOwner="",historyScope="",historyMode="entries",historyTypeFilter="all",historyQuery="",historyReturnGroup="";
    private int historyIndex,historyTop;
    private boolean quietRender;
    private LinearLayout undoContainer;
    private String undoUid="",undoGroup="",undoExpense="",undoTitle="";
    private boolean undoNeedsTimer;
    private final FirebaseApi api = new FirebaseApi();
    private SharedPreferences prefs;
    private String page = "Groups", selectedGroup = "", pendingEmail = "", loginName = "", loginEmail = "", pendingInvite = "";
    private String authMode = "signin";
    private long lastResendMillis;
    private Button resendButton;
    private boolean appLocked, pendingGoogleDelete;
    private static final int RC_GOOGLE_SIGN_IN = 9001;
    private static final int RC_DEVICE_LOCK = 9002;
    private final Runnable resendTick = new Runnable() {
        @Override public void run() {
            if (destroyed || resendButton == null) return;
            int wait = AuthSecurity.resendCooldownSeconds(lastResendMillis, System.currentTimeMillis());
            if (wait > 0) {
                resendButton.setEnabled(false);
                resendButton.setAlpha(0.55f);
                resendButton.setText("Resend email in " + wait + "s");
                syncHandler.postDelayed(this, 1000L);
            } else {
                resendButton.setEnabled(!foregroundBusy);
                resendButton.setAlpha(foregroundBusy ? 0.55f : 1f);
                resendButton.setText("Resend verification email");
            }
        }
    };
    private final android.os.Handler syncHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private JSONObject state = new JSONObject();
    private LinearLayout root, content;
    private TextView connectionStatus;
    private boolean busy, destroyed, cached, visible, foregroundBusy;
    private final Set<Button> actionButtons=Collections.newSetFromMap(new WeakHashMap<Button,Boolean>());
    private ProgressBar refreshProgress;
    private AlertDialog loadingDialog;
    private TextView loadingTitle, loadingHint;
    private String loadingMessage="", pendingError="", notificationUid="", notificationGroup="";
    private Runnable pendingAction;
    private final Runnable undoExpiry=()->{undoExpense="";updateUndoBanner();};
    private final Runnable historySearch=()->{if(historyAdapter!=null&&page.equals("History")){updateHistoryRows();if(historyList!=null)historyList.setSelection(0);}};
    private final Runnable slowRequest=()->{if(loadingHint!=null&&foregroundBusy)loadingHint.setText(R.string.loading_slow);};
    private final Runnable sync = () -> { if(!destroyed && api.authenticated()) { if(busy) scheduleRefresh(); else refresh(false); } };
    private int dp(float n) { return (int)(getResources().getDisplayMetrics().density * n + .5f); }
    private JSONObject obj(Object... pairs) {
        JSONObject o = new JSONObject();
        try { for (int i=0; i<pairs.length; i+=2) o.put((String)pairs[i], pairs[i+1]); } catch (Exception e) { throw new IllegalArgumentException(e); }
        return o;
    }
    private JSONArray arr(String key) { JSONArray a = state.optJSONArray(key); return a == null ? new JSONArray() : a; }
    private JSONArray safeArr(JSONObject o, String key) { JSONArray a = o == null ? null : o.optJSONArray(key); return a == null ? new JSONArray() : a; }
    private long safeLong(JSONObject o, String parent, String key) { JSONObject p = o == null ? null : o.optJSONObject(parent); return p == null ? 0L : p.optLong(key); }
    private String me() { return state.optJSONObject("user") == null ? "" : state.optJSONObject("user").optString("id"); }
    private String name(String id) {
        if (id.equals(me())) return "You";
        for (int i=0; i<arr("users").length(); i++) { JSONObject p = arr("users").optJSONObject(i); if (p.optString("id").equals(id)) return p.optString("name"); }
        return "Member";
    }
    private String money(long cents, String currency) { return currency + " " + String.format(Locale.US, "%,.2f", cents / 100.0); }
    private GradientDrawable background(int color, int radius) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d; }
    private android.graphics.drawable.Drawable ripple(int color,int radius){return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(colors.ripple),background(color,radius),background(Color.WHITE,radius));}
    private Button secondaryButton(LinearLayout parent,String text,Runnable action){
        Button b=button(parent,text,action);
        b.setTextColor(TEAL);
        b.setBackground(LiquidGlass.chip(this,colors,false,14));
        return b;
    }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    private TextView label(LinearLayout parent, String text, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(text); t.setTextSize(size); t.setTextColor(color); t.setPadding(0,dp(4),0,dp(4));
        if (bold) t.setTypeface(null, Typeface.BOLD); parent.addView(t); return t;
    }
    private Button button(LinearLayout parent, String text, Runnable action) {
        Button b = new Button(this); b.setText(text); b.setAllCaps(false); b.setTextSize(14); b.setTextColor(ON_PRIMARY); b.setMinHeight(dp(48)); b.setBackground(LiquidGlass.primaryButton(this,colors,14));
        b.setStateListAnimator(null);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,dp(50)); lp.topMargin=dp(10); lp.bottomMargin=dp(4); parent.addView(b,lp); b.setOnClickListener(v -> action.run()); LiquidGlass.applyPressFeedback(b); registerButton(b); return b;
    }
    private LinearLayout card(LinearLayout parent) {
        LinearLayout c=column(); c.setPadding(dp(18),dp(14),dp(18),dp(16));
        c.setBackground(LiquidGlass.card(this,colors,18));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.topMargin=dp(12); parent.addView(c,p); return c;
    }
    private EditText input(LinearLayout parent, String title, String value, int type) {
        label(parent,title,12,MUTED,true); EditText e=new EditText(this); e.setText(value); e.setTextSize(16); e.setTextColor(INK); e.setHintTextColor(MUTED); e.setSingleLine(true); e.setInputType(type); e.setPadding(dp(14),dp(10),dp(14),dp(10)); e.setMinHeight(dp(48));
        e.setBackground(LiquidGlass.inputField(this,colors,14)); parent.addView(e,new LinearLayout.LayoutParams(-1,-2)); return e;
    }
    private Spinner spinner(LinearLayout parent, String title, List<String> items) {
        label(parent,title,12,MUTED,true); Spinner s=new Spinner(this); s.setMinimumHeight(dp(48));
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,items); adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); s.setAdapter(adapter); parent.addView(s,new LinearLayout.LayoutParams(-1,-2)); return s;
    }
    private void toast(String message) { Toast.makeText(this,message,Toast.LENGTH_LONG).show(); }
    @Override public void onCreate(Bundle saved) {
        AppCheckInit.installIfAvailable(getApplicationContext());
        UiTheme.apply(this);super.onCreate(saved);colors=UiTheme.colors(this);TEAL=colors.accent;INK=colors.text;MUTED=colors.muted;BG=colors.background;ORANGE=colors.debt;SURFACE=colors.surface;INSET=colors.inset;ON_PRIMARY=colors.onPrimary;UiTheme.bars(this);
        prefs=getSharedPreferences("splitledger-firebase",MODE_PRIVATE);
        if (saved != null) { page=saved.getString("page","Groups"); selectedGroup=saved.getString("group",""); pendingEmail=saved.getString("pending",""); loginName=saved.getString("name",""); loginEmail=saved.getString("email",""); authMode=saved.getString("authMode","signin"); lastResendMillis=saved.getLong("lastResendMillis",0L); appLocked=saved.getBoolean("appLocked",false); }
        if(saved!=null){historyReturnGroup=saved.getString("historyReturnGroup","");historyScope=saved.getString("historyScope","");historyMode=saved.getString("historyMode","entries");historyTypeFilter=saved.getString("historyTypeFilter","all");historyQuery=saved.getString("historyQuery","");historyIndex=saved.getInt("historyIndex",0);historyTop=saved.getInt("historyTop",0);}
        if(page.equals("Activity"))page="History";
        pendingEmail=api.pendingEmail();
        pendingInvite=prefs.getString("pending-invite","");
        readInviteIntent(getIntent());
        if(!pendingInvite.isEmpty())page="Friends";
        readNotificationIntent(getIntent());
        try { state=new JSONObject(prefs.getString("cache-"+api.uid(),"{}")); cached=state.has("user"); } catch(Exception ignored) { }
        api.listenAuthState(()->{
            if(destroyed)return;
            syncHandler.removeCallbacks(sync);
            state=new JSONObject();recoveryHistory=new JSONObject();selectedGroup="";pendingEmail=api.pendingEmail();appLocked=false;
            toast("Your session ended. Please sign in again.");
            render();
        });
        if(saved==null&&api.authenticated()&&appLockEnabled()){appLocked=true;}
        render(); if (api.authenticated()&&!appLocked) { startWatching(); refresh(!state.has("user")); }
    }
    private void readNotificationIntent(Intent intent){
        if(intent!=null&&NotificationPresenter.OPEN.equals(intent.getAction())){notificationUid=intent.getStringExtra("notificationUid");notificationGroup=intent.getStringExtra("notificationGroup");if(notificationUid==null)notificationUid="";if(notificationGroup==null)notificationGroup="";page="Groups";selectedGroup="";}
    }
    private void applyNotificationRoute(){
        if(notificationUid.isEmpty()||!api.authenticated())return;
        if(notificationUid.equals(api.uid())){page="Groups";selectedGroup=group(notificationGroup)==null?"":notificationGroup;}
        else toast("This notification belongs to a different account.");
        notificationUid="";notificationGroup="";
    }
    private void maybeOfferNotifications(){if(visible&&!busy&&api.authenticated()&&state.has("user"))NotificationCenter.maybeOffer(this);}
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(request==NotificationCenter.PERMISSION_REQUEST)NotificationCenter.reconcile(this);}
    private void readInviteIntent(Intent intent){
        if(intent==null||intent.getData()==null)return;
        String id=InviteLinks.parse(intent.getData().toString());
        if(!id.isEmpty()){pendingInvite=id;prefs.edit().putString("pending-invite",id).apply();page="Friends";selectedGroup="";}
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);readInviteIntent(intent);readNotificationIntent(intent);render();if(api.authenticated())refresh();}
    private void clearInvite(){pendingInvite="";prefs.edit().remove("pending-invite").apply();setIntent(new Intent(this,MainActivity.class));}
    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); out.putString("page",page); out.putString("group",selectedGroup); out.putString("pending",pendingEmail); out.putString("name",loginName); out.putString("email",loginEmail); out.putString("authMode",authMode); out.putLong("lastResendMillis",lastResendMillis); out.putBoolean("appLocked",appLocked); out.putString("historyReturnGroup",historyReturnGroup);out.putString("historyScope",historyScope);out.putString("historyMode",historyMode);out.putString("historyTypeFilter",historyTypeFilter);out.putString("historyQuery",historyQuery);if(historyList!=null){out.putInt("historyIndex",historyList.getFirstVisiblePosition());View top=historyList.getChildAt(0);out.putInt("historyTop",top==null?0:top.getTop());} }
    @Override protected void onDestroy() { destroyed=true; pendingAction=null; syncHandler.removeCallbacks(sync); syncHandler.removeCallbacks(slowRequest);syncHandler.removeCallbacks(undoExpiry);syncHandler.removeCallbacks(historySearch);syncHandler.removeCallbacks(resendTick); hideLoadingDialog(); api.close(); super.onDestroy(); }
    @Override protected void onStart() { super.onStart(); visible=true; if(api.authenticated()&&!appLocked)startWatching(); if(foregroundBusy)showLoading(); if(!pendingError.isEmpty())showRequestError(pendingError); if(api.authenticated()&&!appLocked)NotificationCenter.reconcile(this); }
    @Override protected void onStop() { visible=false; hideLoadingDialog(); api.stopWatching(); syncHandler.removeCallbacks(sync); syncHandler.removeCallbacks(resendTick); super.onStop(); }
    private boolean appLockEnabled(){String u=api.uid();return !u.isEmpty()&&prefs.getBoolean("app-lock-"+u,false);}
    private boolean deviceSecure(){android.app.KeyguardManager km=(android.app.KeyguardManager)getSystemService(KEYGUARD_SERVICE);return km!=null&&km.isDeviceSecure();}
    @SuppressWarnings("deprecation")
    private void promptDeviceUnlock(){
        android.app.KeyguardManager km=(android.app.KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        if(km==null||!km.isDeviceSecure()){appLocked=false;render();if(api.authenticated()){startWatching();refresh(!state.has("user"));}return;}
        Intent i=km.createConfirmDeviceCredentialIntent("Unlock SplitLedger","Verify your identity to access your shared ledger.");
        if(i==null){appLocked=false;render();return;}
        startActivityForResult(i,RC_DEVICE_LOCK);
    }
    @SuppressWarnings("deprecation")
    private void startGoogleSignIn(boolean forDeletion){
        int resId=getResources().getIdentifier("default_web_client_id","string",getPackageName());
        if(resId==0){
            new AlertDialog.Builder(this)
                .setTitle("Google Sign-In not configured")
                .setMessage("Enable Google in Firebase Console → Authentication → Sign-in method, register your SHA-1 fingerprint, download the updated google-services.json into android/app/, and rebuild.")
                .setPositiveButton("OK",null).show();
            return;
        }
        pendingGoogleDelete=forDeletion;
        String webClientId=getString(resId);
        com.google.android.gms.auth.api.signin.GoogleSignInOptions gso=new com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(webClientId).requestEmail().build();
        com.google.android.gms.auth.api.signin.GoogleSignInClient client=com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(this,gso);
        // Sign out cached picker so users can explicitly choose which Google account to use.
        client.signOut().addOnCompleteListener(this,t->startActivityForResult(client.getSignInIntent(),RC_GOOGLE_SIGN_IN));
    }
    @Override @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==RC_DEVICE_LOCK){
            if(resultCode==RESULT_OK){appLocked=false;render();if(api.authenticated()){startWatching();refresh(!state.has("user"));}}
            else toast("Unlock required to open SplitLedger.");
            return;
        }
        if(requestCode==RC_GOOGLE_SIGN_IN){
            if(resultCode!=RESULT_OK||data==null){pendingGoogleDelete=false;return;}
            try{
                com.google.android.gms.auth.api.signin.GoogleSignInAccount acct=com.google.android.gms.auth.api.signin.GoogleSignIn.getSignedInAccountFromIntent(data).getResult(com.google.android.gms.common.api.ApiException.class);
                String idToken=acct==null?null:acct.getIdToken();
                if(idToken==null||idToken.isEmpty()){pendingGoogleDelete=false;toast("Google did not return an ID token. Verify your SHA-1 in Firebase Console.");return;}
                if(pendingGoogleDelete){
                    pendingGoogleDelete=false;
                    String oldUid=api.uid();
                    call("POST","/auth/delete",obj("idToken",idToken),res->{clearAccountLocal(oldUid);toast("Account deleted.");render();});
                }else{
                    call("POST","/auth/google",obj("idToken",idToken),res->{pendingEmail=api.pendingEmail();appLocked=false;render();if(api.authenticated()){startWatching();refresh();}});
                }
            }catch(com.google.android.gms.common.api.ApiException ex){
                pendingGoogleDelete=false;
                showRequestError("Google Sign-In failed (code "+ex.getStatusCode()+"). Check your Firebase SHA-1 fingerprint and Google Sign-In settings.");
            }
        }
    }
    private void clearAccountLocal(String oldUid){
        syncHandler.removeCallbacks(sync);
        prefs.edit().remove("cache-"+oldUid).remove("history-"+oldUid).remove("app-lock-"+oldUid).apply();
        recoveryHistory=new JSONObject();state=new JSONObject();selectedGroup="";pendingEmail="";appLocked=false;
    }
    private void startWatching(){if(visible)api.watch(this::scheduleRefresh);}
    private void scheduleRefresh(){syncHandler.removeCallbacks(sync);syncHandler.postDelayed(sync,800);}
    private void registerButton(Button button){
        actionButtons.add(button);button.setEnabled(!foregroundBusy);button.setAlpha(foregroundBusy?.55f:1f);
    }
    private void updateLoadingViews(){
        for(Button button:new ArrayList<>(actionButtons)){button.setEnabled(!foregroundBusy);button.setAlpha(foregroundBusy?.55f:1f);}
        if(refreshProgress!=null)refreshProgress.setVisibility(busy&&!foregroundBusy?View.VISIBLE:View.INVISIBLE);
        if(historyList!=null)historyList.setEnabled(!foregroundBusy);
    }
    private String loadingMessage(String method,String path){
        int message=R.string.loading_request;
        if(path.equals("/auth/signup"))message=R.string.loading_signup;
        else if(path.equals("/auth/signin"))message=R.string.loading_signin;
        else if(path.equals("/auth/verify"))message=R.string.loading_verify;
        else if(path.equals("/auth/resend"))message=R.string.loading_email;
        else if(path.equals("/auth/reset"))message=R.string.loading_reset;
        else if(path.equals("/auth/logout"))message=R.string.loading_signout;
        else if(path.equals("/auth/google"))message=R.string.loading_signin;
        else if(path.equals("/auth/profile")||path.equals("/auth/password")||path.equals("/auth/delete"))message=R.string.loading_request;
        else if(path.equals("/state"))message=R.string.loading_refresh;
        else if(path.equals("/history"))message=R.string.loading_history;
        else if(path.endsWith("/restore"))message=R.string.loading_restore;
        else if(path.equals("/groups"))message=R.string.loading_group;
        else if(path.endsWith("/invites"))message=R.string.loading_invite;
        else if(path.endsWith("/accept"))message=R.string.loading_join;
        else if(path.endsWith("/decline")||path.endsWith("/cancel"))message=R.string.loading_invitation_update;
        else if(method.equals("DELETE"))message=R.string.loading_delete;
        else if(path.endsWith("/settle"))message=R.string.loading_payment;
        else if(path.endsWith("/expenses"))message=R.string.loading_expense;
        return getString(message);
    }
    private void showLoading(){
        if(destroyed||isFinishing()||!visible)return;
        if(loadingDialog==null){
            LinearLayout panel=column();panel.setPadding(dp(26),dp(26),dp(26),dp(24));
            ProgressBar spinner=new ProgressBar(this);spinner.setIndeterminate(true);
            spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(TEAL));
            LinearLayout.LayoutParams wheel=new LinearLayout.LayoutParams(dp(42),dp(42));wheel.gravity=Gravity.CENTER_HORIZONTAL;wheel.bottomMargin=dp(14);panel.addView(spinner,wheel);
            loadingTitle=label(panel,loadingMessage,19,INK,true);loadingTitle.setGravity(Gravity.CENTER);loadingTitle.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            loadingHint=label(panel,getString(R.string.loading_wait),14,MUTED,false);loadingHint.setGravity(Gravity.CENTER);loadingHint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            loadingDialog=new AlertDialog.Builder(this).setView(panel).setCancelable(false).create();
            loadingDialog.setCanceledOnTouchOutside(false);
            if(loadingDialog.getWindow()!=null)loadingDialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        }
        loadingTitle.setText(loadingMessage);loadingHint.setText(R.string.loading_wait);
        if(!loadingDialog.isShowing())loadingDialog.show();
        loadingDialog.getWindow().setBackgroundDrawable(LiquidGlass.dialogSurface(this,colors,24));
        syncHandler.removeCallbacks(slowRequest);syncHandler.postDelayed(slowRequest,8000);
        updateLoadingViews();
    }
    private void hideLoadingDialog(){
        syncHandler.removeCallbacks(slowRequest);
        if(loadingDialog!=null){loadingDialog.dismiss();loadingDialog=null;loadingTitle=null;loadingHint=null;}
    }
    private void showRequestError(String message){
        if(destroyed||isFinishing())return;
        if(!visible){pendingError=message;return;}
        pendingError="";
        new AlertDialog.Builder(this).setTitle("Unable to complete request").setMessage(message).setPositiveButton("OK",null).show();
    }
    private void finishLoading(){foregroundBusy=false;hideLoadingDialog();updateLoadingViews();if(undoNeedsTimer){undoNeedsTimer=false;syncHandler.removeCallbacks(undoExpiry);syncHandler.postDelayed(undoExpiry,8000);}}
    private void finishRequest(){
        if(busy)return;
        if(pendingAction!=null){Runnable next=pendingAction;pendingAction=null;next.run();}
        else {finishLoading();maybeOfferNotifications();}
    }
    private void call(String method,String path,JSONObject body,java.util.function.Consumer<JSONObject> success){request(method,path,body,success,true);}
    private void request(String method,String path,JSONObject body,java.util.function.Consumer<JSONObject> success,boolean foreground){
        if(destroyed)return;
        if(busy){
            // User actions wait for an active background refresh rather than being dropped.
            if(foreground&&!foregroundBusy){pendingAction=()->request(method,path,body,success,true);foregroundBusy=true;loadingMessage=loadingMessage(method,path);showLoading();}
            return;
        }
        busy=true;
        if(foreground){foregroundBusy=true;loadingMessage=loadingMessage(method,path);showLoading();}else updateLoadingViews();
        if(connectionStatus!=null)connectionStatus.setText(R.string.connecting);
        api.request(method,path,body,(data,error,status)->{
            if(destroyed)return;
            busy=false;
            if(connectionStatus!=null){connectionStatus.setText(error==null?getString(R.string.connection_ready):getString(R.string.connection_retry));connectionStatus.setVisibility(error!=null||cached?View.VISIBLE:View.GONE);}
            try{
                if(!api.authenticated()&&!path.startsWith("/auth/")){state=new JSONObject();pendingEmail=api.pendingEmail();render();}
                if(error!=null){
                    if(foreground){
                        finishLoading();
                        if(path.equals("/auth/signup")&&!api.pendingEmail().isEmpty()){pendingEmail=api.pendingEmail();render();}
                        showRequestError(error);
                    }
                    return;
                }
                success.accept(data);
            }finally{finishRequest();}
        });
    }
    private void refresh(){refresh(true);}
    private void refresh(boolean foreground){request("GET","/state",null,data->{
        boolean changed=cached||!data.toString().equals(state.toString());state=data;cached=false;startWatching();NotificationCenter.acceptState(this,data);if(!ReminderStore.activeUid(this).equals(api.uid()))NotificationCenter.reconcile(this);applyNotificationRoute();prefs.edit().putString("cache-"+api.uid(),data.toString()).apply();
        if(page.equals("History")){if(changed||foreground||!recoveryHistory.has("trash"))loadHistory(foreground);}else if(changed||foreground)renderQuietly();
    },foreground);}
    private void ensureHistoryOwner(){if(!api.uid().equals(historyOwner)){historyOwner=api.uid();try{recoveryHistory=new JSONObject(prefs.getString("history-"+historyOwner,"{}"));}catch(Exception e){recoveryHistory=new JSONObject();}}}
    private void loadHistory(boolean foreground){request("GET","/history",null,data->{ensureHistoryOwner();recoveryHistory=data;prefs.edit().putString("history-"+api.uid(),data.toString()).apply();if(page.equals("History"))renderQuietly();},foreground);}
    private void renderQuietly(){
        int scroll=currentScroll==null?0:currentScroll.getScrollY();if(historyList!=null){historyIndex=historyList.getFirstVisiblePosition();View first=historyList.getChildAt(0);historyTop=first==null?0:first.getTop();}
        quietRender=true;render();if(currentScroll!=null)currentScroll.post(()->{if(currentScroll!=null)currentScroll.scrollTo(0,scroll);});
    }
    private void openHistory(String groupId){historyReturnGroup=groupId;historyScope=groupId;historyMode="entries";historyIndex=0;historyTop=0;page="History";selectedGroup="";render();loadHistory(true);}
    private void offerUndo(String groupId,String expenseId,String title){undoUid=api.uid();undoGroup=groupId;undoExpense=expenseId;undoTitle=title;undoNeedsTimer=true;syncHandler.removeCallbacks(undoExpiry);updateUndoBanner();}
    private void updateUndoBanner(){
        if(undoContainer==null)return;undoContainer.removeAllViews();boolean show=api.authenticated()&&api.uid().equals(undoUid)&&!undoExpense.isEmpty();undoContainer.setVisibility(show?View.VISIBLE:View.GONE);if(!show)return;
        undoContainer.setBackground(LiquidGlass.card(this,colors,14));undoContainer.setPadding(dp(14),dp(4),dp(8),dp(4));TextView message=new TextView(this);message.setText(R.string.entry_moved_to_deleted);message.setTextColor(INK);message.setTextSize(13);undoContainer.addView(message,new LinearLayout.LayoutParams(0,-2,1));
        Button undo=new Button(this);undo.setAllCaps(false);undo.setText(R.string.undo);undo.setTextColor(TEAL);undo.setStateListAnimator(null);undo.setBackground(LiquidGlass.chip(this,colors,false,12));undoContainer.addView(undo,new LinearLayout.LayoutParams(-2,dp(42)));LiquidGlass.applyPressFeedback(undo);registerButton(undo);
        undo.setOnClickListener(v->{String groupId=undoGroup,id=undoExpense;syncHandler.removeCallbacks(undoExpiry);call("POST","/groups/"+groupId+"/trash/"+id+"/restore",obj(),data->{undoExpense="";updateUndoBanner();toast("Entry restored.");refresh();});});
    }
    private void deleteEntry(JSONObject g,JSONObject e,AlertDialog details){
        new AlertDialog.Builder(this).setTitle("Move to Recently deleted?").setMessage("Balances will update immediately. You can restore this entry for 30 days.").setNegativeButton("Keep",null).setPositiveButton("Move to deleted",(d,w)->call("DELETE","/groups/"+g.optString("id")+"/expenses/"+e.optString("id"),null,data->{details.dismiss();offerUndo(g.optString("id"),e.optString("id"),e.optString("description"));refresh();})).show();
    }
    private void mutate(String method,String path,JSONObject body, AlertDialog dialog) { call(method,path,body,data -> { if(dialog!=null)dialog.dismiss(); if(!pendingInvite.isEmpty()&&path.startsWith("/invites/"+pendingInvite+"/"))clearInvite(); refresh(); }); }
    private void render() {
        boolean animate=!quietRender;quietRender=false;ensureHistoryOwner();currentScroll=null;historyList=null;historyAdapter=null;
        FrameLayout outer=new FrameLayout(this);
        outer.addView(new LiquidGlass.BackdropView(this,colors.dark),new FrameLayout.LayoutParams(-1,-1));
        root=column();root.setBackgroundColor(Color.TRANSPARENT);root.setPadding(dp(16),dp(8),dp(16),dp(8));
        outer.addView(root,new FrameLayout.LayoutParams(-1,-1));
        root.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(dp(16)+insets.getSystemWindowInsetLeft(),dp(8)+insets.getSystemWindowInsetTop(),dp(16)+insets.getSystemWindowInsetRight(),dp(8)+insets.getSystemWindowInsetBottom());return insets.consumeSystemWindowInsets();});
        setContentView(outer);root.requestApplyInsets();

        // Floating frosted glass header bar with SplitLedger logo
        LinearLayout brand=row();
        brand.setBackground(LiquidGlass.card(this,colors,20));
        brand.setPadding(dp(10),dp(6),dp(10),dp(6));
        brand.setMinimumHeight(dp(56));
        ImageView logoBadge=new ImageView(this);
        logoBadge.setImageResource(R.drawable.brand_logo);
        logoBadge.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logoBadge.setContentDescription(getString(R.string.app_name));
        brand.addView(logoBadge,new LinearLayout.LayoutParams(dp(38),dp(38)));
        TextView brandName=label(brand,getString(R.string.app_name),18,INK,true);
        brandName.setSingleLine(true);brandName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        brandName.setPadding(dp(10),0,dp(6),0);
        brandName.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        if(api.authenticated()){
            Button refreshBtn=iconButton(brand,"Refresh data","refresh",TEAL,this::refresh);
            LinearLayout.LayoutParams rlp=(LinearLayout.LayoutParams)refreshBtn.getLayoutParams();
            rlp.width=dp(44);rlp.height=dp(44);rlp.rightMargin=dp(6);
            refreshBtn.setLayoutParams(rlp);
        }
        Button themeToggle=new Button(this);themeToggle.setAllCaps(false);themeToggle.setText(colors.dark?"Light":"Dark");themeToggle.setTextSize(12);themeToggle.setTextColor(TEAL);themeToggle.setPadding(dp(12),0,dp(12),0);themeToggle.setMinWidth(0);themeToggle.setMinimumWidth(0);themeToggle.setSingleLine(true);themeToggle.setStateListAnimator(null);
        themeToggle.setBackground(LiquidGlass.chip(this,colors,false,16));
        themeToggle.setOnClickListener(v->UiTheme.save(this,colors.dark?"light":"dark"));
        LiquidGlass.applyPressFeedback(themeToggle);
        brand.addView(themeToggle,new LinearLayout.LayoutParams(-2,dp(38)));
        root.addView(brand,new LinearLayout.LayoutParams(-1,-2));

        refreshProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);refreshProgress.setIndeterminate(true);refreshProgress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(TEAL));refreshProgress.setContentDescription(getString(R.string.loading_refresh));LinearLayout.LayoutParams progressLayout=new LinearLayout.LayoutParams(-1,dp(3));progressLayout.topMargin=dp(5);progressLayout.bottomMargin=dp(2);root.addView(refreshProgress,progressLayout);refreshProgress.setVisibility(busy&&!foregroundBusy?View.VISIBLE:View.INVISIBLE);
        undoContainer=row();root.addView(undoContainer,new LinearLayout.LayoutParams(-1,-2));updateUndoBanner();
        // Full-height transparent scroll viewport so content stays visible right down to the floating dock
        content=column();content.setPadding(0,dp(4),0,page.equals("History")?0:dp(84));
        FrameLayout stage=new FrameLayout(this);root.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        if(api.authenticated()&&page.equals("History"))stage.addView(content,new FrameLayout.LayoutParams(-1,-1));
        else{
            currentScroll=new ScrollView(this);currentScroll.setVerticalScrollBarEnabled(false);currentScroll.setFillViewport(true);currentScroll.setSmoothScrollingEnabled(true);currentScroll.addView(content);stage.addView(currentScroll,new FrameLayout.LayoutParams(-1,-1));
        }
        connectionStatus=null;
        if(api.authenticated()&&appLocked){lockedScreen();return;}
        if(!api.authenticated()){login();return;}
        connectionStatus=label(content,cached?"Saved copy · Refresh for the latest balances":"",12,MUTED,false);
        connectionStatus.setVisibility(cached?View.VISIBLE:View.GONE);
        if(page.equals("Groups"))groups();else if(page.equals("Friends"))friends();else if(page.equals("History"))history();else account();
        // Compact circular frosted-glass '+' FAB floating over content (zero full-row blockage)
        if(page.equals("Groups")){
            Button add=new Button(this);
            add.setText("");
            add.setContentDescription(selectedGroup.isEmpty()?"New group":"Add expense");
            add.setBackground(LiquidGlass.primaryFab(this,colors));
            add.setStateListAnimator(null);
            android.graphics.drawable.Drawable plus=LedgerVisuals.icon("plus",ON_PRIMARY);
            plus.setBounds(0,0,dp(24),dp(24));
            add.setCompoundDrawables(plus,null,null,null);
            add.setPadding(dp(16),dp(16),dp(16),dp(16));
            add.setMinWidth(0);add.setMinimumWidth(0);add.setMinHeight(0);add.setMinimumHeight(0);
            add.setElevation(dp(8));
            FrameLayout.LayoutParams fabLp=new FrameLayout.LayoutParams(dp(56),dp(56),Gravity.BOTTOM|Gravity.END);
            fabLp.setMargins(dp(8),dp(8),dp(4),dp(12));
            stage.addView(add,fabLp);
            LiquidGlass.applyPressFeedback(add);
            registerButton(add);
            add.setOnClickListener(v->{JSONObject g=group(selectedGroup);if(g==null)newGroup();else expenseForm(g);});
        }
        // Floating frosted glass bottom navigation dock
        LinearLayout nav=row();
        nav.setBackground(LiquidGlass.navDock(this,colors));
        nav.setPadding(dp(6),dp(6),dp(6),dp(6));
        nav.setElevation(dp(8));
        LinearLayout.LayoutParams navLp=new LinearLayout.LayoutParams(-1,-2);navLp.topMargin=dp(6);
        root.addView(nav,navLp);
        String[] tabs={"Groups","Friends","History","Account"},icons={"home","people","history","person"};
        for(int i=0;i<tabs.length;i++){
            String tab=tabs[i];Button b=new Button(this);b.setAllCaps(false);b.setText(tab.equals("Groups")?"Home":tab);b.setTextSize(11);b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);b.setPadding(dp(2),dp(6),dp(2),dp(4));b.setStateListAnimator(null);
            boolean active=page.equals(tab);
            b.setTextColor(active?TEAL:MUTED);
            b.setBackground(active?LiquidGlass.activeTabPill(this,colors):ripple(Color.TRANSPARENT,20));
            android.graphics.drawable.Drawable icon=LedgerVisuals.icon(icons[i],active?TEAL:MUTED);icon.setBounds(0,0,dp(21),dp(21));b.setCompoundDrawables(null,icon,null,null);b.setCompoundDrawablePadding(dp(2));
            LinearLayout.LayoutParams tabLp=new LinearLayout.LayoutParams(0,dp(56),1);
            tabLp.setMargins(i>0?dp(4):0,0,0,0);
            nav.addView(b,tabLp);LiquidGlass.applyPressFeedback(b);registerButton(b);
            b.setOnClickListener(v->{historyReturnGroup="";page=tab;selectedGroup="";historyIndex=0;historyTop=0;render();if(tab.equals("History"))loadHistory(true);});
        }
        if(animate&&(android.os.Build.VERSION.SDK_INT<26||android.animation.ValueAnimator.areAnimatorsEnabled())){content.setAlpha(.55f);content.setTranslationY(dp(8));content.animate().alpha(1f).translationY(0).setDuration(180).start();}
    }
    private void lockedScreen(){
        LinearLayout hero=column();hero.setGravity(Gravity.CENTER_HORIZONTAL);hero.setPadding(0,dp(48),0,dp(12));content.addView(hero);
        ImageView heroLogo=new ImageView(this);heroLogo.setImageResource(R.drawable.brand_logo);heroLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);heroLogo.setContentDescription(getString(R.string.app_name));
        hero.addView(heroLogo,new LinearLayout.LayoutParams(dp(84),dp(84)));
        LinearLayout c=card(content);
        TextView title=label(c,"SplitLedger is locked",22,INK,true);title.setGravity(Gravity.CENTER);
        TextView hint=label(c,"Verify with your device PIN, pattern, or biometrics to view your balances.",14,MUTED,false);hint.setGravity(Gravity.CENTER);
        button(c,"Unlock SplitLedger",this::promptDeviceUnlock);
        secondaryButton(c,"Sign out",()->{String oldUid=api.uid();call("POST","/auth/logout",obj(),data->{clearAccountLocal(oldUid);render();});});
    }
    private EditText passwordField(LinearLayout parent,String title){
        label(parent,title,12,MUTED,true);
        LinearLayout wrap=row();wrap.setBackground(LiquidGlass.inputField(this,colors,14));wrap.setPadding(dp(4),0,dp(4),0);
        EditText e=new EditText(this);e.setTextSize(16);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setBackground(null);e.setPadding(dp(12),dp(10),dp(6),dp(10));e.setMinHeight(dp(48));
        wrap.addView(e,new LinearLayout.LayoutParams(0,-2,1));
        Button eye=new Button(this);eye.setAllCaps(false);eye.setText("Show");eye.setTextSize(12);eye.setTextColor(TEAL);eye.setStateListAnimator(null);
        eye.setBackground(ripple(Color.TRANSPARENT,12));eye.setPadding(dp(10),0,dp(10),0);eye.setMinWidth(0);eye.setMinimumWidth(0);
        final boolean[] shown={false};
        eye.setOnClickListener(v->{
            shown[0]=!shown[0];int pos=e.getSelectionEnd();
            e.setInputType(InputType.TYPE_CLASS_TEXT|(shown[0]?InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD:InputType.TYPE_TEXT_VARIATION_PASSWORD));
            e.setSelection(Math.max(0,Math.min(pos,e.length())));
            eye.setText(shown[0]?"Hide":"Show");
        });
        wrap.addView(eye,new LinearLayout.LayoutParams(-2,dp(44)));
        parent.addView(wrap,new LinearLayout.LayoutParams(-1,-2));
        return e;
    }
    private void attachStrengthMeter(LinearLayout parent,EditText password){
        LinearLayout bars=row();LinearLayout.LayoutParams barWrapLp=new LinearLayout.LayoutParams(-1,dp(6));barWrapLp.topMargin=dp(8);barWrapLp.bottomMargin=dp(2);
        parent.addView(bars,barWrapLp);
        View[] segs=new View[4];
        for(int i=0;i<4;i++){View seg=new View(this);seg.setBackground(background(INSET,4));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);lp.setMargins(i>0?dp(4):0,0,0,0);bars.addView(seg,lp);segs[i]=seg;}
        TextView status=label(parent,"Use 8+ characters with a mix of letters and numbers.",12,MUTED,false);
        Runnable update=()->{
            AuthSecurity.PasswordStrength s=AuthSecurity.assessPassword(password.getText().toString());
            int col=s.score>=3?TEAL:(s.score==2?0xFFEAB308:ORANGE);
            for(int i=0;i<4;i++)segs[i].setBackground(background(i<s.score?col:INSET,4));
            status.setTextColor(s.score==0?MUTED:col);
            status.setText((s.score==0?"":s.label+" · ")+s.hint);
        };
        password.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence x,int a,int b,int c){}public void onTextChanged(CharSequence x,int a,int b,int c){}public void afterTextChanged(android.text.Editable x){update.run();}});
    }
    private void login() {
        resendButton=null;syncHandler.removeCallbacks(resendTick);
        LinearLayout hero=row();hero.setPadding(0,dp(10),0,dp(6));content.addView(hero);
        ImageView heroLogo=new ImageView(this);heroLogo.setImageResource(R.drawable.brand_logo);heroLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);heroLogo.setContentDescription(getString(R.string.app_name));
        hero.addView(heroLogo,new LinearLayout.LayoutParams(dp(68),dp(68)));
        LinearLayout heroCopy=column();heroCopy.setPadding(dp(14),0,0,0);hero.addView(heroCopy,new LinearLayout.LayoutParams(0,-2,1));
        label(heroCopy,getString(R.string.app_name),26,INK,true);
        label(heroCopy,"Split the bills. Keep the friendships.",13,MUTED,false);
        LinearLayout c=card(content);
        if(!pendingInvite.isEmpty())label(c,"You have a group invitation. Sign in with the email address it was sent to.",14,TEAL,true);
        if(!pendingEmail.isEmpty()) {
            label(c,"Verify your email",22,INK,true);
            label(c,"Open the Firebase verification link sent to "+pendingEmail+". Check your spam folder too.",14,MUTED,false);
            button(c,"I’ve verified my email",()->call("POST","/auth/verify",obj(),data->{pendingEmail="";startWatching();refresh();}));
            resendButton=secondaryButton(c,"Resend verification email",()->{
                int wait=AuthSecurity.resendCooldownSeconds(lastResendMillis,System.currentTimeMillis());
                if(wait>0){toast("Please wait "+wait+"s before resending.");return;}
                call("POST","/auth/resend",obj(),data->{lastResendMillis=System.currentTimeMillis();toast("Verification email sent.");syncHandler.post(resendTick);});
            });
            syncHandler.post(resendTick);
            secondaryButton(c,"Use a different account",()->call("POST","/auth/logout",obj(),data->{pendingEmail="";lastResendMillis=0;state=new JSONObject();render();}));
            return;
        }
        // Tab switcher: Sign in / Create account
        LinearLayout modeRow=row();c.addView(modeRow);
        boolean signup=authMode.equals("signup");
        String[][] authTabs={{"signin","Sign in"},{"signup","Create account"}};
        for(int i=0;i<authTabs.length;i++){
            String key=authTabs[i][0];boolean active=authMode.equals(key);
            Button tab=new Button(this);tab.setAllCaps(false);tab.setText(authTabs[i][1]);tab.setTextSize(13);tab.setTypeface(null,Typeface.BOLD);tab.setSingleLine(true);tab.setStateListAnimator(null);
            tab.setTextColor(active?ON_PRIMARY:INK);tab.setBackground(LiquidGlass.chip(this,colors,active,14));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(44),1);lp.setMargins(i>0?dp(8):0,dp(2),0,dp(8));
            modeRow.addView(tab,lp);LiquidGlass.applyPressFeedback(tab);
            tab.setOnClickListener(v->{if(!authMode.equals(key)){authMode=key;render();}});
        }
        label(c,signup?"Create your secure account":"Welcome back",20,INK,true);
        EditText name=signup?input(c,"Your name",loginName,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS):null;
        EditText address=input(c,"Email address",loginEmail,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText password=passwordField(c,signup?"Password (8+ characters)":"Password");
        EditText confirm=null;
        if(signup){attachStrengthMeter(c,password);confirm=passwordField(c,"Confirm password");}
        final EditText confirmRef=confirm;
        if(!signup){
            button(c,"Sign in",()->{
                try{loginEmail=AuthSecurity.normalizeEmail(address.getText().toString());}catch(IllegalArgumentException ex){address.setError(ex.getMessage());address.requestFocus();return;}
                String pw=password.getText().toString();
                if(pw.isEmpty()){password.setError("Enter your password");password.requestFocus();return;}
                call("POST","/auth/signin",obj("email",loginEmail,"password",pw),data->{pendingEmail=api.pendingEmail();render();if(api.authenticated()){startWatching();refresh();}});
            });
            secondaryButton(c,"Forgot password?",()->{
                try{String mail=AuthSecurity.normalizeEmail(address.getText().toString());call("POST","/auth/reset",obj("email",mail),data->toast("If this email has an account, a password reset link will arrive shortly."));}
                catch(IllegalArgumentException ex){address.setError(ex.getMessage());address.requestFocus();}
            });
        }else{
            button(c,"Create account",()->{
                try{loginName=AuthSecurity.sanitizeName(name.getText().toString());}catch(IllegalArgumentException ex){name.setError(ex.getMessage());name.requestFocus();return;}
                try{loginEmail=AuthSecurity.normalizeEmail(address.getText().toString());}catch(IllegalArgumentException ex){address.setError(ex.getMessage());address.requestFocus();return;}
                String pw=password.getText().toString();
                try{AuthSecurity.validateNewPassword(pw);}catch(IllegalArgumentException ex){password.setError(ex.getMessage());password.requestFocus();return;}
                try{AuthSecurity.validatePasswordMatch(pw,confirmRef.getText().toString());}catch(IllegalArgumentException ex){confirmRef.setError(ex.getMessage());confirmRef.requestFocus();return;}
                call("POST","/auth/signup",obj("name",loginName,"email",loginEmail,"password",pw),data->{lastResendMillis=System.currentTimeMillis();pendingEmail=api.pendingEmail();render();});
            });
        }
        LinearLayout sep=row();sep.setPadding(0,dp(10),0,dp(2));c.addView(sep);
        View l1=new View(this);l1.setBackgroundColor(LiquidGlass.withAlpha(INK,35));sep.addView(l1,new LinearLayout.LayoutParams(0,dp(1),1));
        TextView orLbl=label(sep,"  OR  ",11,MUTED,true);orLbl.setPadding(dp(4),0,dp(4),0);
        View l2=new View(this);l2.setBackgroundColor(LiquidGlass.withAlpha(INK,35));sep.addView(l2,new LinearLayout.LayoutParams(0,dp(1),1));
        secondaryButton(c,"Continue with Google",()->startGoogleSignIn(false));
        label(content,"Protected by Firebase Auth UID verification, TLS, and strict Firestore rules. Invited by a friend? Use the invited email address.",12,MUTED,false);
    }
    private JSONObject group(String id) { for(int i=0;i<arr("groups").length();i++){JSONObject g=arr("groups").optJSONObject(i);if(g.optString("id").equals(id))return g;}return null; }
    private void groups() {
        if(!selectedGroup.isEmpty()){JSONObject g=group(selectedGroup);if(g!=null){groupDetail(g);return;}selectedGroup="";}
        label(content,"Track balances",26,INK,true);label(content,"A little clarity for everything you share.",14,MUTED,false);
        List<NotificationLogic.Balance> all=new ArrayList<>();for(int i=0;i<arr("groups").length();i++){JSONObject g=arr("groups").optJSONObject(i);all.add(new NotificationLogic.Balance(g.optString("id"),g.optString("currency"),safeLong(g,"balances",me())));}
        Map<String,NotificationLogic.Total> totals=NotificationLogic.totals(all,"");
        LinearLayout overview=card(content);label(overview,"YOUR BALANCES",11,MUTED,true);
        if(totals.isEmpty())label(overview,"All clear. Start a group below.",16,TEAL,true);
        for(Map.Entry<String,NotificationLogic.Total> e:totals.entrySet()){
            LinearLayout balanceRow=row();balanceRow.setPadding(0,dp(4),0,dp(2));overview.addView(balanceRow);
            LinearLayout owe=column(),receive=column();
            owe.setPadding(0,0,dp(12),0);receive.setPadding(dp(14),0,0,0);
            balanceRow.addView(owe,new LinearLayout.LayoutParams(0,-2,1));
            View divider=new View(this);divider.setBackgroundColor(LiquidGlass.withAlpha(colors.dark?0xFFFFFFFF:0xFF18181B,colors.dark?34:22));
            LinearLayout.LayoutParams divLp=new LinearLayout.LayoutParams(dp(1),dp(48));balanceRow.addView(divider,divLp);
            balanceRow.addView(receive,new LinearLayout.LayoutParams(0,-2,1));
            label(owe,"You owe",12,MUTED,false);label(owe,money(e.getValue().owe,e.getKey()),20,ORANGE,true);
            label(receive,"You are owed",12,MUTED,false);label(receive,money(e.getValue().receive,e.getKey()),20,TEAL,true);
        }
        LinearLayout heading=row();heading.setPadding(0,dp(6),0,0);TextView groupTitle=label(heading,"Your groups",20,INK,true);groupTitle.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));content.addView(heading);
        if(arr("groups").length()==0){LinearLayout empty=card(content);label(empty,"Good company, shared expenses",20,INK,true);label(empty,"Tap New group to start, then invite your friends by email.",14,MUTED,false);}
        for(int i=0;i<arr("groups").length();i++){
            JSONObject g=arr("groups").optJSONObject(i);LinearLayout c=card(content),line=row();c.addView(line);avatar(line,g.optString("name"),true);
            LinearLayout copy=column();copy.setPadding(dp(14),0,dp(8),0);line.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
            label(copy,g.optString("name"),18,INK,true);label(copy,safeArr(g,"memberIds").length()+" members · "+g.optString("currency"),12,MUTED,false);
            long net=safeLong(g,"balances",me());label(copy,net==0?"All settled up":(net>0?"You get back ":"You owe ")+money(Math.abs(net),g.optString("currency")),14,net<0?ORANGE:TEAL,true);
            TextView chevron=new TextView(this);android.graphics.drawable.Drawable ch=LedgerVisuals.icon("chevron",MUTED);ch.setBounds(0,0,dp(20),dp(20));chevron.setCompoundDrawables(ch,null,null,null);chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            line.addView(chevron,new LinearLayout.LayoutParams(dp(20),dp(20)));
            c.setBackground(LiquidGlass.cardRipple(this,colors,18));LiquidGlass.applyPressFeedback(c);c.setFocusable(true);c.setClickable(true);c.setContentDescription(g.optString("name")+". Open group");c.setOnClickListener(v->{selectedGroup=g.optString("id");render();});
        }
    }
    private Button iconButton(LinearLayout parent,String description,String icon,int color,Runnable action){Button b=new Button(this);b.setText("");b.setContentDescription(description);b.setPadding(dp(12),dp(12),dp(12),dp(12));b.setStateListAnimator(null);b.setBackground(ripple(Color.TRANSPARENT,24));android.graphics.drawable.Drawable d=LedgerVisuals.icon(icon,color);d.setBounds(0,0,dp(24),dp(24));b.setCompoundDrawables(d,null,null,null);b.setMinWidth(0);b.setMinimumWidth(0);parent.addView(b,new LinearLayout.LayoutParams(dp(48),dp(48)));LiquidGlass.applyPressFeedback(b);registerButton(b);b.setOnClickListener(v->action.run());return b;}
    private TextView avatar(LinearLayout parent,String value,boolean group){TextView a=new TextView(this);a.setGravity(Gravity.CENTER);a.setTextSize(18);a.setTypeface(null,Typeface.BOLD);a.setTextColor(group?(colors.dark?TEAL:Color.WHITE):TEAL);a.setBackground(group?LiquidGlass.tintedRipple(this,colors,colors.dark?0xE81C1C22:0xF018181B,14,colors.dark?0x55FFFFFF:0x44FFFFFF):LiquidGlass.chip(this,colors,false,28));if(group){android.graphics.drawable.Drawable heart=LedgerVisuals.icon("heart",colors.dark?TEAL:Color.WHITE);heart.setBounds(0,0,dp(22),dp(22));a.setCompoundDrawables(null,heart,null,null);a.setPadding(dp(15),dp(13),dp(15),0);}else a.setText(value.isEmpty()?"?":value.substring(0,1).toUpperCase(Locale.ROOT));parent.addView(a,new LinearLayout.LayoutParams(dp(52),dp(52)));a.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return a;}
    private Button compactAction(LinearLayout parent,String text,boolean primary,Runnable action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(text);b.setTextSize(13);b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setPadding(dp(10),0,dp(10),0);b.setMinWidth(0);b.setMinimumWidth(0);b.setStateListAnimator(null);
        b.setTextColor(primary?ON_PRIMARY:INK);
        b.setBackground(primary?LiquidGlass.primaryButton(this,colors,14):LiquidGlass.chip(this,colors,false,14));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);
        lp.setMargins(parent.getChildCount()>0?dp(8):0,dp(6),0,dp(6));
        parent.addView(b,lp);LiquidGlass.applyPressFeedback(b);registerButton(b);b.setOnClickListener(v->action.run());return b;
    }

    private AlertDialog form(String title, LinearLayout body) {
        ScrollView scroll=new ScrollView(this); scroll.addView(body); body.setPadding(dp(22),dp(6),dp(22),dp(20));
        AlertDialog d=new AlertDialog.Builder(this).setTitle(title).setView(scroll).setNegativeButton("Cancel",null).create(); d.show();
        if(d.getWindow()!=null){d.getWindow().setBackgroundDrawable(LiquidGlass.dialogSurface(this,colors,24));d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}return d;
    }
    private void newGroup() {
        LinearLayout b=column(); EditText n=input(b,"Group name","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        Spinner currency=spinner(b,"Group currency",Arrays.asList("INR","USD","EUR","GBP","CAD","AUD","SGD"));label(b,"For your personal circle: up to 7 members per group.",13,MUTED,false);
        AlertDialog d=form("A new shared chapter",b);
        String requestId=UUID.randomUUID().toString().replace("-","");
        button(b,"Create group",()->call("POST","/groups",obj("requestId",requestId,"name",n.getText().toString(),"currency",currency.getSelectedItem().toString()),g->{d.dismiss();selectedGroup=g.optString("id");refresh();}));
    }
    private String balanceSummaryText(JSONObject g){
        String currency=g.optString("currency");
        StringBuilder sb=new StringBuilder(g.optString("name")).append(" — Balances (").append(currency).append(")\n");
        JSONArray ids=safeArr(g,"memberIds");
        for(int i=0;i<ids.length();i++){String id=ids.optString(i);long net=safeLong(g,"balances",id);sb.append("• ").append(name(id)).append(": ").append(net==0?"Settled up":(net<0?"owes ":"gets back ")+money(Math.abs(net),currency)).append("\n");}
        JSONArray debts=safeArr(g,"debts");
        if(debts.length()>0){sb.append("\nSuggested payments:\n");for(int i=0;i<debts.length();i++){JSONObject d=debts.optJSONObject(i);sb.append("• ").append(name(d.optString("from"))).append(" → ").append(name(d.optString("to"))).append(": ").append(money(d.optLong("cents"),currency)).append("\n");}}
        else sb.append("\nEveryone is settled up!");
        return sb.toString().trim();
    }
    private void shareText(String subject,String text){
        Intent share=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT,subject).putExtra(Intent.EXTRA_TEXT,text);
        try{startActivity(Intent.createChooser(share,subject));}catch(android.content.ActivityNotFoundException ex){
            ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText(subject,text));
            toast("Copied to clipboard.");
        }
    }
    private String csvCell(String s){if(s==null)return "\"\"";return "\""+s.replace("\"","\"\"")+"\"";}
    private void exportExpensesCsv(String scopeGroupId){
        StringBuilder csv=new StringBuilder("Date,Group,Type,Description,Currency,Amount,CreatedBy\n");
        int count=0;
        for(int i=0;i<arr("expenses").length();i++){
            JSONObject e=arr("expenses").optJSONObject(i);
            String gid=e.optString("groupId");
            if(!scopeGroupId.isEmpty()&&!scopeGroupId.equals(gid))continue;
            JSONObject g=group(gid);
            String gname=g==null?"Group":g.optString("name");
            String mode=e.optString("mode").equals("payment")?"payment":"expense";
            String amt=String.format(Locale.US,"%.2f",e.optLong("cents")/100.0);
            csv.append(csvCell(e.optString("date"))).append(",")
               .append(csvCell(gname)).append(",")
               .append(csvCell(mode)).append(",")
               .append(csvCell(e.optString("description"))).append(",")
               .append(csvCell(e.optString("currency"))).append(",")
               .append(amt).append(",")
               .append(csvCell(name(e.optString("createdBy")))).append("\n");
            count++;
        }
        if(count==0){toast("No expenses to export yet.");return;}
        shareText("SplitLedger CSV export ("+count+" entries)",csv.toString());
    }
    private LedgerInsights.Result groupInsights(JSONObject g){
        List<LedgerInsights.Entry> entries=new ArrayList<>();
        for(int i=0;i<arr("expenses").length();i++){
            JSONObject e=arr("expenses").optJSONObject(i);
            if(!g.optString("id").equals(e.optString("groupId")))continue;
            long share=0;JSONArray splits=e.optJSONArray("splits");
            if(splits!=null)for(int j=0;j<splits.length();j++){JSONObject s=splits.optJSONObject(j);if(me().equals(s.optString("userId")))share=s.optLong("owed");}
            entries.add(new LedgerInsights.Entry(e.optString("date"),e.optLong("cents"),share,e.optString("mode").equals("payment")));
        }
        return LedgerInsights.summarize(entries);
    }
    private void groupDetail(JSONObject g) {
        LinearLayout banner=column();banner.setBackground(new LedgerVisuals.Banner());banner.setPadding(dp(6),dp(6),dp(6),dp(16));content.addView(banner,new LinearLayout.LayoutParams(-1,dp(128)));LinearLayout tools=row();banner.addView(tools);iconButton(tools,"Back to groups","back",Color.WHITE,()->{selectedGroup="";render();});Space space=new Space(this);tools.addView(space,new LinearLayout.LayoutParams(0,1,1));iconButton(tools,"Share balance summary","share",Color.WHITE,()->shareText(g.optString("name")+" balances",balanceSummaryText(g)));iconButton(tools,"Search group transactions","search",Color.WHITE,()->openHistory(g.optString("id")));iconButton(tools,"Group options","settings",Color.WHITE,()->groupOptions(g));
        LinearLayout identity=row();identity.setPadding(0,dp(12),0,dp(4));content.addView(identity);avatar(identity,g.optString("name"),true);LinearLayout copy=column();copy.setPadding(dp(12),0,0,0);identity.addView(copy,new LinearLayout.LayoutParams(0,-2,1));label(copy,g.optString("name"),22,INK,true);label(copy,safeArr(g,"memberIds").length()+" members · "+g.optString("currency"),12,MUTED,false);
        String currency=g.optString("currency");long net=safeLong(g,"balances",me());label(content,net==0?"You’re all settled up":(net<0?"You owe ":"You get back ")+money(Math.abs(net),currency),22,net<0?ORANGE:TEAL,true);
        LinearLayout actionsRow1=row();content.addView(actionsRow1);
        compactAction(actionsRow1,"Settle up",true,()->chooseSettlement(g));
        compactAction(actionsRow1,"Balances",false,()->showBalances(g));
        LinearLayout actionsRow2=row();content.addView(actionsRow2);
        compactAction(actionsRow2,"Totals",false,()->showInsights(g,false));
        compactAction(actionsRow2,"Charts",false,()->showInsights(g,true));
        LedgerInsights.Result stats=groupInsights(g);
        LinearLayout statRow=row();content.addView(statRow);
        String[][] statItems={{"EXPENSES",String.valueOf(stats.count)},{"TOTAL",money(stats.expenses,currency)},{"YOUR SHARE",money(stats.share,currency)}};
        for(int i=0;i<statItems.length;i++){LinearLayout tile=column();tile.setBackground(LiquidGlass.card(this,colors,14));tile.setPadding(dp(10),dp(10),dp(10),dp(10));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(0,dp(4),i<2?dp(6):0,dp(4));statRow.addView(tile,lp);label(tile,statItems[i][0],10,MUTED,true);label(tile,statItems[i][1],13,i==2?TEAL:INK,true);}
        LinearLayout status=card(content);label(status,"Keep your group in balance",18,INK,true);label(status,"Add shared expenses here. Find every expense and payment in your group’s history.",14,MUTED,false);secondaryButton(status,"View group history",()->openHistory(g.optString("id")));
        label(content,"People in this group",18,INK,true);LinearLayout people=row();content.addView(people);HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);LinearLayout chips=row();strip.addView(chips);people.addView(strip);JSONArray members=g.optJSONArray("memberIds");for(int i=0;i<members.length();i++){String id=members.optString(i);LinearLayout person=column();person.setGravity(Gravity.CENTER);person.setPadding(dp(8),dp(10),dp(8),dp(10));avatar(person,name(id),false);label(person,name(id),12,MUTED,false);chips.addView(person);}
        secondaryButton(content,"Invite a friend",()->inviteForm(g));
    }
    private void groupOptions(JSONObject g){LinearLayout b=column();label(b,g.optString("name"),22,INK,true);label(b,g.optString("currency")+" · Up to 7 members",14,MUTED,false);AlertDialog d=form("Group options",b);secondaryButton(b,"Invite by email",()->{d.dismiss();inviteForm(g);});secondaryButton(b,"Copy balance summary",()->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("Group balances",balanceSummaryText(g)));toast("Balance summary copied.");d.dismiss();});secondaryButton(b,"Share balance summary",()->{d.dismiss();shareText(g.optString("name")+" balances",balanceSummaryText(g));});secondaryButton(b,"Export group CSV",()->{d.dismiss();exportExpensesCsv(g.optString("id"));});secondaryButton(b,"View group history",()->{d.dismiss();openHistory(g.optString("id"));});secondaryButton(b,"Refresh balances",()->{d.dismiss();refresh();});}
    private void chooseSettlement(JSONObject g){List<JSONObject> choices=new ArrayList<>();JSONArray debts=safeArr(g,"debts");for(int i=0;i<debts.length();i++){JSONObject debt=debts.optJSONObject(i);if(debt.optString("from").equals(me()))choices.add(debt);}if(choices.isEmpty()){new AlertDialog.Builder(this).setTitle("Nothing for you to pay").setMessage("You have no outstanding payment to record. If someone owes you, they can record their payment from their account.").setPositiveButton("View balances",(d,w)->showBalances(g)).setNegativeButton("Close",null).show();return;}String[] names=new String[choices.size()];for(int i=0;i<names.length;i++)names[i]=name(choices.get(i).optString("to"))+" · "+money(choices.get(i).optLong("cents"),g.optString("currency"));new AlertDialog.Builder(this).setTitle("Who are you paying?").setItems(names,(d,w)->settleForm(g,choices.get(w))).setNegativeButton("Cancel",null).show();}
    private void showBalances(JSONObject g){LinearLayout b=column();String currency=g.optString("currency");JSONArray ids=safeArr(g,"memberIds");for(int i=0;i<ids.length();i++){String id=ids.optString(i);long net=safeLong(g,"balances",id);LinearLayout line=row();line.setPadding(0,dp(10),0,dp(10));b.addView(line);avatar(line,name(id),false);LinearLayout copy=column();copy.setPadding(dp(12),0,0,0);line.addView(copy,new LinearLayout.LayoutParams(0,-2,1));label(copy,name(id),16,INK,true);label(copy,net==0?"Settled up":(net<0?"Owes ":"Gets back ")+money(Math.abs(net),currency),14,net<0?ORANGE:TEAL,false);}label(b,"Suggested payments",18,INK,true);JSONArray debts=safeArr(g,"debts");if(debts.length()==0)label(b,"Everyone is settled up.",14,TEAL,false);for(int i=0;i<debts.length();i++){JSONObject debt=debts.optJSONObject(i);label(b,name(debt.optString("from"))+" → "+name(debt.optString("to"))+" · "+money(debt.optLong("cents"),currency),14,INK,false);}AlertDialog d=form("Group balances",b);LinearLayout shareRow=row();b.addView(shareRow);compactAction(shareRow,"Copy summary",false,()->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("Group balances",balanceSummaryText(g)));toast("Balance summary copied.");});compactAction(shareRow,"Share summary",false,()->{d.dismiss();shareText(g.optString("name")+" balances",balanceSummaryText(g));});}
    private void showInsights(JSONObject g,boolean charts){LedgerInsights.Result data=groupInsights(g);LinearLayout b=column();String currency=g.optString("currency");label(b,g.optString("name"),20,INK,true);label(b,charts?"Monthly spending":"Group totals",14,MUTED,false);label(b,money(data.expenses,currency),32,INK,true);label(b,data.count+" expenses · All time · Excludes payments",12,MUTED,false);if(charts){if(data.months.isEmpty())label(b,"Add your first expense to see monthly spending.",14,MUTED,false);else{List<String> months=new ArrayList<>(data.months.keySet());if(months.size()>6)months=new ArrayList<>(months.subList(months.size()-6,months.size()));List<Long> amounts=new ArrayList<>();List<String> values=new ArrayList<>();List<String> names=new ArrayList<>();for(String month:months){amounts.add(data.months.get(month));values.add(money(data.months.get(month),currency));try{names.add(new SimpleDateFormat("MMM yyyy",Locale.getDefault()).format(new SimpleDateFormat("yyyy-MM",Locale.US).parse(month)));}catch(Exception ex){names.add(month);}}label(b,"Most recent 6 months with expenses",12,MUTED,false);b.addView(new LedgerVisuals.Bars(this,names,amounts,values,colors),new LinearLayout.LayoutParams(-1,-2));}}else{label(b,"Your share of expenses",14,MUTED,false);label(b,money(data.share,currency),24,TEAL,true);label(b,"Recorded payments",14,MUTED,false);label(b,money(data.payments,currency),24,INK,true);if(data.count>0){label(b,"Average expense",14,MUTED,false);label(b,money(data.expenses/data.count,currency),20,INK,true);}}AlertDialog d=form(charts?"Spending charts":"Totals",b);Button switchView=secondaryButton(b,charts?"View totals":"View spending charts",()->{d.dismiss();showInsights(g,!charts);});switchView.setTextColor(TEAL);}

    private void inviteForm(JSONObject g) {
        LinearLayout b=column();label(b,"Create an invitation for their email, then share it with your email app. They can also find it in Friends after signing up.",14,MUTED,false);
        EditText e=input(b,"Friend’s email","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        AlertDialog d=form("Invite to "+g.optString("name"),b);
        String requestId=UUID.randomUUID().toString().replace("-","");
        button(b,"Create invitation & open email",()->call("POST","/groups/"+g.optString("id")+"/invites",obj("requestId",requestId,"email",e.getText().toString()),data->{d.dismiss();shareInvite(data);refresh();}));
    }
    private void shareInvite(JSONObject invite){
        String address=invite.optString("email"),groupName=invite.optString("groupName"),id=invite.optString("id");
        String subject=InviteLinks.subject(groupName),body=InviteLinks.body(groupName,address,id,invite.optBoolean("webReady"));
        Intent email=new Intent(Intent.ACTION_SENDTO,Uri.parse(InviteLinks.mailto(address,subject,body)));
        email.putExtra(Intent.EXTRA_EMAIL,new String[]{address});email.putExtra(Intent.EXTRA_SUBJECT,subject);email.putExtra(Intent.EXTRA_TEXT,body);
        try{startActivity(email);}catch(android.content.ActivityNotFoundException ex){
            Intent share=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT,subject).putExtra(Intent.EXTRA_TEXT,body);
            try{startActivity(Intent.createChooser(share,"Share invitation"));}catch(android.content.ActivityNotFoundException unavailable){
                ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("SplitLedger invitation",body));toast("Invitation message copied. Paste it into email or a message.");
            }
        }
    }
    private void pasteInviteForm(){
        LinearLayout b=column();label(b,"Paste the link or invitation code from your friend's message. Use the email address they invited.",14,MUTED,false);
        EditText value=input(b,"Invitation link or code","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        AlertDialog d=form("Open an invitation",b);
        button(b,"Find invitation",()->{String id=InviteLinks.parse(value.getText().toString());if(id.isEmpty()){toast("Paste a complete SplitLedger invite link or its 32-character code.");return;}pendingInvite=id;prefs.edit().putString("pending-invite",id).apply();d.dismiss();page="Friends";refresh();});
    }
    private AlertDialog editor(String title,LinearLayout body){
        FrameLayout outer=new FrameLayout(this);
        outer.addView(new LiquidGlass.BackdropView(this,colors.dark),new FrameLayout.LayoutParams(-1,-1));
        LinearLayout shell=column();shell.setBackgroundColor(Color.TRANSPARENT);
        LinearLayout toolbar=row();toolbar.setBackground(LiquidGlass.card(this,colors,18));toolbar.setPadding(dp(4),dp(2),dp(4),dp(2));
        LinearLayout.LayoutParams barLp=new LinearLayout.LayoutParams(-1,dp(56));barLp.setMargins(dp(12),dp(8),dp(12),dp(4));
        shell.addView(toolbar,barLp);
        AlertDialog d=new AlertDialog.Builder(this).create();iconButton(toolbar,"Back","back",INK,d::dismiss);TextView heading=label(toolbar,title,19,INK,true);heading.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));Button save=iconButton(toolbar,"Save "+title.toLowerCase(Locale.ROOT),"check",TEAL,()->{});save.setTag("editor-save");ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);body.setPadding(dp(18),dp(8),dp(18),dp(28));scroll.addView(body);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));outer.addView(shell,new FrameLayout.LayoutParams(-1,-1));d.setView(outer,0,0,0,0);d.show();if(d.getWindow()!=null){d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);d.getWindow().setLayout(-1,-1);d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);}shell.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets.consumeSystemWindowInsets();});shell.requestApplyInsets();return d;
    }
    private void editorSave(AlertDialog d,Runnable action){View save=d.getWindow().getDecorView().findViewWithTag("editor-save");if(save!=null)save.setOnClickListener(v->action.run());}
    private EditText lineInput(LinearLayout parent,String hint,String value,int type,int size){EditText e=new EditText(this);e.setText(value);e.setHint(hint);e.setContentDescription(hint);e.setTextSize(size);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setSingleLine(true);e.setInputType(type);e.setMinHeight(dp(56));e.setPadding(dp(4),dp(8),dp(4),dp(8));e.setBackgroundTintList(android.content.res.ColorStateList.valueOf(TEAL));parent.addView(e,new LinearLayout.LayoutParams(-1,-2));return e;}
    private void calendar(EditText date){Calendar initial=Calendar.getInstance();try{initial.setTime(new SimpleDateFormat("yyyy-MM-dd",Locale.US).parse(date.getText().toString()));}catch(Exception ignored){}new android.app.DatePickerDialog(this,(view,y,m,d)->date.setText(String.format(Locale.US,"%04d-%02d-%02d",y,m+1,d)),initial.get(Calendar.YEAR),initial.get(Calendar.MONTH),initial.get(Calendar.DAY_OF_MONTH)).show();}
    private void calculator(EditText target){((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(target.getWindowToken(),0);LinearLayout b=column();EditText expression=lineInput(b,"Calculation",target.getText().toString(),InputType.TYPE_CLASS_TEXT,28);expression.setShowSoftInputOnFocus(false);expression.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});TextView hint=label(b,"Use +, −, × and ÷. Results round to two decimals.",13,MUTED,false);AlertDialog d=form("Calculator",b);String[][] keys={{"7","8","9","÷"},{"4","5","6","×"},{"1","2","3","−"},{".","0","⌫","+"}};for(String[] keysRow:keys){LinearLayout row=row();b.addView(row);for(String key:keysRow){Button k=compactAction(row,key,false,()->{int start=Math.max(0,expression.getSelectionStart()),end=Math.max(start,expression.getSelectionEnd());if(key.equals("⌫")){if(start!=end)expression.getText().delete(start,end);else if(start>0)expression.getText().delete(start-1,start);}else expression.getText().replace(start,end,key);});k.setTextSize(23);}}
        LinearLayout last=row();b.addView(last);compactAction(last,"Clear",false,()->expression.setText(""));compactAction(last,"=",false,()->{try{expression.setText(AmountCalculator.evaluate(expression.getText().toString()));expression.setSelection(expression.length());hint.setText("Calculation ready");}catch(IllegalArgumentException e){hint.setText(e.getMessage());}});button(b,"Use amount",()->{try{String amount=AmountCalculator.evaluate(expression.getText().toString());LedgerMath.amount(amount);target.setText(amount);target.setSelection(target.length());d.dismiss();}catch(IllegalArgumentException e){hint.setText(e.getMessage());}});
    }
    private void expenseForm(JSONObject g) {
        LinearLayout b=column();
        LinearLayout whoHeader=row();b.addView(whoHeader);
        TextView whoLabel=label(whoHeader,"WITH YOU AND",11,MUTED,true);whoLabel.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        JSONArray ids=g.optJSONArray("memberIds");List<String> names=new ArrayList<>();for(int i=0;i<ids.length();i++)names.add(name(ids.optString(i)));
        List<CheckBox> included=new ArrayList<>();
        Button toggleAll=new Button(this);toggleAll.setAllCaps(false);toggleAll.setText("Clear all");toggleAll.setTextSize(11);toggleAll.setTextColor(TEAL);toggleAll.setStateListAnimator(null);toggleAll.setBackground(LiquidGlass.chip(this,colors,false,12));toggleAll.setPadding(dp(10),0,dp(10),0);toggleAll.setMinWidth(0);toggleAll.setMinimumWidth(0);whoHeader.addView(toggleAll,new LinearLayout.LayoutParams(-2,dp(34)));LiquidGlass.applyPressFeedback(toggleAll);
        HorizontalScrollView people=new HorizontalScrollView(this);people.setHorizontalScrollBarEnabled(false);LinearLayout chips=row();people.addView(chips);b.addView(people);
        for(int i=0;i<ids.length();i++){CheckBox chip=new CheckBox(this);chip.setText(names.get(i));chip.setChecked(true);chip.setTextSize(13);chip.setTextColor(INK);chip.setButtonTintList(android.content.res.ColorStateList.valueOf(TEAL));chip.setBackground(LiquidGlass.chip(this,colors,false,24));chip.setPadding(dp(10),dp(4),dp(14),dp(4));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(46));lp.setMargins(0,dp(6),dp(8),dp(8));chips.addView(chip,lp);included.add(chip);}
        toggleAll.setOnClickListener(v->{boolean anyChecked=false;for(CheckBox c:included)if(c.isChecked())anyChecked=true;boolean target=!anyChecked;for(CheckBox c:included)c.setChecked(target);toggleAll.setText(target?"Clear all":"Select all");});

        LinearLayout formCard=card(b);
        LinearLayout descriptionRow=row();formCard.addView(descriptionRow);TextView category=new TextView(this);category.setBackground(LiquidGlass.chip(this,colors,false,12));android.graphics.drawable.Drawable receipt=LedgerVisuals.icon("receipt",TEAL);receipt.setBounds(0,0,dp(22),dp(22));category.setCompoundDrawables(receipt,null,null,null);category.setPadding(dp(11),dp(11),0,0);descriptionRow.addView(category,new LinearLayout.LayoutParams(dp(44),dp(44)));category.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);LinearLayout descriptionWrap=column();descriptionWrap.setPadding(dp(12),0,0,0);descriptionRow.addView(descriptionWrap,new LinearLayout.LayoutParams(0,-2,1));EditText description=lineInput(descriptionWrap,"What was this expense for?","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,19);
        // Quick category presets
        HorizontalScrollView catStrip=new HorizontalScrollView(this);catStrip.setHorizontalScrollBarEnabled(false);LinearLayout catRow=row();catStrip.addView(catRow);formCard.addView(catStrip);
        for(String preset:new String[]{"Food","Travel","Groceries","Rent","Utilities","Fun"}){
            Button chip=new Button(this);chip.setAllCaps(false);chip.setText(preset);chip.setTextSize(12);chip.setTextColor(TEAL);chip.setStateListAnimator(null);chip.setBackground(LiquidGlass.chip(this,colors,false,16));chip.setPadding(dp(12),0,dp(12),0);chip.setMinWidth(0);chip.setMinimumWidth(0);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(34));lp.setMargins(0,dp(6),dp(6),dp(6));catRow.addView(chip,lp);LiquidGlass.applyPressFeedback(chip);
            chip.setOnClickListener(v->{description.setText(preset);description.setSelection(preset.length());});
        }

        label(formCard,"AMOUNT",11,MUTED,true);LinearLayout amountRow=row();formCard.addView(amountRow);TextView currency=label(amountRow,g.optString("currency"),15,TEAL,true);currency.setPadding(dp(12),dp(12),dp(12),dp(12));currency.setBackground(LiquidGlass.chip(this,colors,false,12));currency.setContentDescription("Currency fixed to "+g.optString("currency")+" for this group");LinearLayout amountWrap=column();amountWrap.setPadding(dp(8),0,0,0);amountRow.addView(amountWrap,new LinearLayout.LayoutParams(0,-2,1));EditText amount=lineInput(amountWrap,"0.00","",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL,32);

        // Quick-add amount chips
        LinearLayout quickAmounts=row();formCard.addView(quickAmounts);
        int[] increments=g.optString("currency").equals("INR")?new int[]{50,100,250,500}:new int[]{10,25,50,100};
        for(int inc:increments){
            Button q=compactAction(quickAmounts,"+"+inc,false,()->{
                long cur=0;String s=amount.getText().toString().trim();
                if(!s.isEmpty()){try{cur=LedgerMath.amount(s);}catch(IllegalArgumentException ex){amount.setError(ex.getMessage());amount.requestFocus();return;}}
                long next=cur+inc*100L;
                if(next>9999999999L){amount.setError("Amount is too large.");return;}
                amount.setText(String.format(Locale.US,"%.2f",next/100.0));
                amount.setSelection(amount.length());
            });
            q.setTextSize(12);
        }

        LinearLayout options=row();formCard.addView(options);LinearLayout payerWrap=column(),splitWrap=column();options.addView(payerWrap,new LinearLayout.LayoutParams(0,-2,1));options.addView(splitWrap,new LinearLayout.LayoutParams(0,-2,1));Spinner payer=spinner(payerWrap,"Paid by",names);for(int i=0;i<ids.length();i++)if(ids.optString(i).equals(me()))payer.setSelection(i);Spinner mode=spinner(splitWrap,"Split",Arrays.asList("Equally","Exact amounts","Percentages","Shares"));
        EditText date=new EditText(this);date.setText(new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date()));LinearLayout toolbar=row();toolbar.setPadding(0,dp(8),0,dp(4));formCard.addView(toolbar);Button groupChip=compactAction(toolbar,g.optString("name"),false,()->toast("Currency and members follow this group."));groupChip.setMaxLines(1);groupChip.setEllipsize(android.text.TextUtils.TruncateAt.END);Button dateChip=compactAction(toolbar,date.getText().toString(),false,()->calendar(date));date.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence t,int a,int c,int f){}public void onTextChanged(CharSequence t,int a,int before,int count){dateChip.setText(t);}public void afterTextChanged(android.text.Editable e){}});compactAction(toolbar,"Calculator",false,()->calculator(amount));
        LinearLayout custom=column();formCard.addView(custom);List<EditText> values=new ArrayList<>();for(int i=0;i<ids.length();i++){EditText value=input(custom,names.get(i),"",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);values.add(value);}

        LinearLayout previewCard=card(b);
        label(previewCard,"LIVE SPLIT PREVIEW",11,MUTED,true);
        TextView preview=label(previewCard,"Enter an amount to preview each person’s share.",13,MUTED,false);
        String[] modeKeys={"equal","exact","percent","shares"};

        Runnable updatePreview=()->{
            int selected=mode.getSelectedItemPosition();
            List<String> peopleIds=new ArrayList<>(),peopleNames=new ArrayList<>(),weights=new ArrayList<>();
            for(int i=0;i<ids.length();i++)if(included.get(i).isChecked()){peopleIds.add(ids.optString(i));peopleNames.add(names.get(i));weights.add(values.get(i).getText().toString().trim());}
            if(peopleIds.isEmpty()){preview.setTextColor(ORANGE);preview.setText("Select at least one participant.");return;}
            String rawAmt=amount.getText().toString().trim();
            if(rawAmt.isEmpty()){preview.setTextColor(MUTED);preview.setText("Enter an amount to preview each person’s share.");return;}
            try{
                long total=LedgerMath.amount(rawAmt);
                long[] shares=LedgerMath.split(total,peopleIds,modeKeys[selected],weights);
                StringBuilder sb=new StringBuilder();
                for(int i=0;i<peopleIds.size();i++){if(i>0)sb.append("\n");sb.append(peopleNames.get(i)).append(": ").append(money(shares[i],g.optString("currency")));}
                preview.setTextColor(TEAL);preview.setText(sb.toString());
            }catch(IllegalArgumentException ex){preview.setTextColor(ORANGE);preview.setText(ex.getMessage());}
        };
        Runnable updateValues=()->{
            int selected=mode.getSelectedItemPosition();custom.setVisibility(selected==0?View.GONE:View.VISIBLE);
            boolean anyChecked=false;
            for(int i=0;i<values.size();i++){EditText value=values.get(i);boolean on=included.get(i).isChecked();if(on)anyChecked=true;value.setEnabled(on);value.setAlpha(on?1f:.4f);value.setHint(selected==1?"Amount":selected==2?"Percent (total 100)":"Number of shares");if(selected==3&&value.length()==0)value.setText("1");}
            toggleAll.setText(anyChecked?"Clear all":"Select all");
            updatePreview.run();
        };
        android.text.TextWatcher previewWatcher=new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int c,int f){}public void afterTextChanged(android.text.Editable s){updatePreview.run();}};
        amount.addTextChangedListener(previewWatcher);
        for(EditText v:values)v.addTextChangedListener(previewWatcher);
        for(CheckBox chip:included)chip.setOnCheckedChangeListener((v,checked)->updateValues.run());
        mode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int pos,long id){updateValues.run();}});
        custom.setVisibility(View.GONE);

        AlertDialog d=editor("Add expense",b);String requestId=UUID.randomUUID().toString().replace("-","");
        Runnable save=()->{
            JSONArray participants=new JSONArray(),weights=new JSONArray();
            List<String> peopleIds=new ArrayList<>(),weightList=new ArrayList<>();
            for(int i=0;i<ids.length();i++)if(included.get(i).isChecked()){String pid=ids.optString(i),w=values.get(i).getText().toString().trim();participants.put(pid);weights.put(w);peopleIds.add(pid);weightList.add(w);}
            if(participants.length()==0){toast("Select at least one participant.");return;}
            if(description.getText().toString().trim().isEmpty()){description.setError("Enter a description");description.requestFocus();return;}
            String rawAmt=amount.getText().toString().trim(),modeKey=modeKeys[mode.getSelectedItemPosition()];
            long total;
            try{total=LedgerMath.amount(rawAmt);}catch(IllegalArgumentException ex){amount.setError(ex.getMessage());amount.requestFocus();return;}
            try{LedgerMath.split(total,peopleIds,modeKey,weightList);}catch(IllegalArgumentException ex){toast(ex.getMessage());return;}
            mutate("POST","/groups/"+g.optString("id")+"/expenses",obj("requestId",requestId,"description",description.getText().toString(),"amount",rawAmt,"date",date.getText().toString(),"payerId",ids.optString(payer.getSelectedItemPosition()),"participants",participants,"mode",modeKey,"values",weights),d);
        };
        editorSave(d,save);button(b,"Save expense",save);description.requestFocus();
    }
    private void expenseDetail(JSONObject g,JSONObject e) {
        LinearLayout b=column();LinearLayout mint=row();mint.setPadding(dp(12),dp(10),dp(12),dp(10));mint.setBackground(background(INSET,10));b.addView(mint);TextView title=label(mint,e.optString("description"),20,INK,true);title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));iconButton(mint,"Group spending charts","chart",TEAL,()->showInsights(g,true));label(b,money(e.optLong("cents"),e.optString("currency")),34,INK,true);label(b,e.optString("date")+" · Added by "+name(e.optString("createdBy")),12,MUTED,false);label(b,e.optString("mode").equals("payment")?"Payment recorded":new HashMap<String,String>(){{put("equal","Split equally");put("exact","Split by exact amounts");put("percent","Split by percentages");put("shares","Split by shares");}}.getOrDefault(e.optString("mode"),"Expense breakdown"),14,TEAL,true);
        JSONArray splits=e.optJSONArray("splits");label(b,"Who paid",16,INK,true);for(int i=0;i<splits.length();i++){JSONObject split=splits.optJSONObject(i);if(split.optLong("paid")==0)continue;LinearLayout line=row();line.setPadding(0,dp(8),0,dp(8));b.addView(line);avatar(line,name(split.optString("userId")),false);LinearLayout copy=column();copy.setPadding(dp(12),0,0,0);line.addView(copy,new LinearLayout.LayoutParams(0,-2,1));label(copy,name(split.optString("userId")),16,INK,true);label(copy,"Paid "+money(split.optLong("paid"),e.optString("currency")),14,TEAL,false);}label(b,e.optString("mode").equals("payment")?"Received by":"Individual shares",16,INK,true);for(int i=0;i<splits.length();i++){JSONObject split=splits.optJSONObject(i);if(split.optLong("owed")==0)continue;LinearLayout line=row();line.setPadding(dp(20),dp(6),0,dp(6));b.addView(line);TextView person=label(line,name(split.optString("userId")),14,INK,false);person.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));label(line,money(split.optLong("owed"),e.optString("currency")),14,INK,true);}
        AlertDialog d=form("Expense details",b);if(RecoveryPolicy.authorized(me(),e.optString("createdBy"),g.optString("ownerId"))){Button remove=secondaryButton(b,"Delete entry",()->deleteEntry(g,e,d));remove.setTextColor(ORANGE);}
    }
    private void settleForm(JSONObject g,JSONObject debt) {
        LinearLayout b=column();Space top=new Space(this);b.addView(top,new LinearLayout.LayoutParams(1,dp(16)));LinearLayout direction=row();direction.setGravity(Gravity.CENTER);b.addView(direction);avatar(direction,name(me()),false);TextView arrow=new TextView(this);android.graphics.drawable.Drawable image=LedgerVisuals.icon("arrow",TEAL);image.setBounds(0,0,dp(36),dp(36));arrow.setCompoundDrawables(image,null,null,null);arrow.setPadding(dp(24),0,dp(24),0);direction.addView(arrow,new LinearLayout.LayoutParams(dp(84),dp(42)));arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);avatar(direction,name(debt.optString("to")),false);TextView who=label(b,"You paid "+name(debt.optString("to")),20,INK,true);who.setGravity(Gravity.CENTER);TextView detail=label(b,"Record a cash or online payment you’ve already made.",14,MUTED,false);detail.setGravity(Gravity.CENTER);
        LinearLayout amountCard=card(b);TextView currency=label(amountCard,g.optString("currency"),15,TEAL,true);currency.setGravity(Gravity.CENTER);EditText amount=lineInput(amountCard,"Payment amount",String.format(Locale.US,"%.2f",debt.optLong("cents")/100.0),InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL,36);amount.setGravity(Gravity.CENTER);
        LinearLayout quickSplit=row();amountCard.addView(quickSplit);
        long fullCents=debt.optLong("cents");
        compactAction(quickSplit,"Half",false,()->{long half=Math.max(1,fullCents/2);amount.setText(String.format(Locale.US,"%.2f",half/100.0));amount.setSelection(amount.length());});
        compactAction(quickSplit,"Full ("+money(fullCents,g.optString("currency"))+")",false,()->{amount.setText(String.format(Locale.US,"%.2f",fullCents/100.0));amount.setSelection(amount.length());});
        label(amountCard,"Outstanding: "+money(fullCents,g.optString("currency")),13,MUTED,false);
        label(b,"This records your payment. Money is not transferred by the app.",13,MUTED,false);
        AlertDialog d=editor("Record payment",b);String requestId=UUID.randomUUID().toString().replace("-","");Runnable save=()->{try{long cents=LedgerMath.amount(amount.getText().toString().trim());if(cents>debt.optLong("cents"))throw new IllegalArgumentException("Payment exceeds this balance.");}catch(IllegalArgumentException ex){amount.setError(ex.getMessage());return;}mutate("POST","/groups/"+g.optString("id")+"/settle",obj("requestId",requestId,"to",debt.optString("to"),"amount",amount.getText().toString().trim()),d);};editorSave(d,save);button(b,"Record payment",save);
    }

    private void friends() {
        label(content,"Better together",30,INK,true);label(content,"Invite friends from any group. They join only when they accept.",14,MUTED,false);
        button(content,"Paste invitation link or code",this::pasteInviteForm);
        if(!pendingInvite.isEmpty()){
            boolean found=false;for(int i=0;i<arr("invites").length();i++)if(pendingInvite.equals(arr("invites").optJSONObject(i).optString("id")))found=true;
            LinearLayout notice=card(content);label(notice,found?"Your invitation is ready below":"Invitation not available",18,TEAL,true);
            label(notice,found?"Review the group below and tap Accept invitation to join.":"Sign in with the invited email. If the invitation expired, was cancelled, or was already accepted, it will not appear here.",14,MUTED,false);
            button(notice,"Dismiss invitation link",()->{clearInvite();render();});
        }
        label(content,"Invitations for you",20,INK,true);
        if(arr("invites").length()==0)label(content,"You’re all caught up. New invitations will appear here.",14,MUTED,false);
        for(int i=0;i<arr("invites").length();i++){JSONObject invite=arr("invites").optJSONObject(i);LinearLayout c=card(content);if(invite.optString("id").equals(pendingInvite))label(c,"FROM YOUR INVITE LINK",12,TEAL,true);label(c,invite.optString("groupName"),20,INK,true);label(c,"You’ve been invited to share expenses.",14,MUTED,false);
            button(c,"Accept invitation",()->mutate("POST","/invites/"+invite.optString("id")+"/accept",obj(),null));button(c,"Decline",()->mutate("POST","/invites/"+invite.optString("id")+"/decline",obj(),null));}
        label(content,"Your people",20,INK,true);
        int count=0;for(int i=0;i<arr("users").length();i++){JSONObject person=arr("users").optJSONObject(i);if(person.optString("id").equals(me()))continue;count++;LinearLayout c=card(content);label(c,person.optString("name"),19,INK,true);label(c,person.optString("email"),14,MUTED,false);}
        if(count==0)label(content,"Create a group and invite your first friend.",14,MUTED,false);
        label(content,"Invitations you created",20,INK,true);
        for(int i=0;i<arr("sentInvites").length();i++){JSONObject invite=arr("sentInvites").optJSONObject(i);LinearLayout c=card(content);label(c,invite.optString("email"),16,INK,true);JSONObject g=group(invite.optString("groupId"));label(c,(g==null?"Group":g.optString("name"))+" · "+invite.optString("status"),13,MUTED,false);
            if(invite.optString("status").equals("pending")){button(c,"Copy invitation code",()->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("SplitLedger invite code",invite.optString("id")));toast("Invitation code copied.");});button(c,"Share invitation again",()->call("POST","/groups/"+invite.optString("groupId")+"/invites",obj("requestId",invite.optString("id"),"email",invite.optString("email")),data->{shareInvite(data);refresh();}));button(c,"Cancel invitation",()->mutate("POST","/invites/"+invite.optString("id")+"/cancel",obj(),null));}
            else if(g!=null&&!invite.optString("status").equals("accepted"))button(c,"Invite again",()->inviteForm(g));
        }
        secondaryButton(content,"Refresh invitations",this::refresh);
    }
    private TextView historySummary;
    private void history(){
        LinearLayout heading=row();TextView title=label(heading,"History",26,INK,true);title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        Button csvBtn=iconButton(heading,"Export CSV","download",TEAL,()->exportExpensesCsv(historyScope));
        LinearLayout.LayoutParams clp=(LinearLayout.LayoutParams)csvBtn.getLayoutParams();clp.width=dp(44);clp.height=dp(44);clp.rightMargin=dp(6);csvBtn.setLayoutParams(clp);
        Button refresh=new Button(this);refresh.setAllCaps(false);refresh.setText(R.string.refresh_history);refresh.setTextColor(TEAL);refresh.setSingleLine(true);refresh.setPadding(dp(14),0,dp(14),0);refresh.setStateListAnimator(null);refresh.setBackground(LiquidGlass.chip(this,colors,false,14));heading.addView(refresh,new LinearLayout.LayoutParams(-2,dp(42)));LiquidGlass.applyPressFeedback(refresh);registerButton(refresh);refresh.setOnClickListener(v->refresh());content.addView(heading);
        LinearLayout modes=row();content.addView(modes);
        String[] modeList={"entries","trash"};
        for(int mi=0;mi<modeList.length;mi++){String mode=modeList[mi];Button chip=new Button(this);chip.setAllCaps(false);chip.setText(mode.equals("entries")?getString(R.string.transactions):getString(R.string.recently_deleted));chip.setTextSize(13);chip.setSingleLine(true);chip.setEllipsize(android.text.TextUtils.TruncateAt.END);chip.setPadding(dp(8),0,dp(8),0);chip.setStateListAnimator(null);boolean selected=historyMode.equals(mode);chip.setTextColor(selected?ON_PRIMARY:TEAL);chip.setBackground(LiquidGlass.chip(this,colors,selected,14));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(44),1);lp.setMargins(mi>0?dp(8):0,dp(8),0,dp(8));modes.addView(chip,lp);LiquidGlass.applyPressFeedback(chip);registerButton(chip);chip.setOnClickListener(v->{historyMode=mode;historyIndex=0;historyTop=0;render();if(!recoveryHistory.has("trash"))loadHistory(true);});}
        if(historyMode.equals("entries")){
            LinearLayout types=row();content.addView(types);
            String[][] typeOpts={{"all","All"},{"expense","Expenses"},{"payment","Payments"}};
            for(int ti=0;ti<typeOpts.length;ti++){String[] opt=typeOpts[ti];Button chip=new Button(this);chip.setAllCaps(false);chip.setText(opt[1]);chip.setTextSize(12);chip.setSingleLine(true);chip.setPadding(dp(6),0,dp(6),0);chip.setStateListAnimator(null);boolean selected=historyTypeFilter.equals(opt[0]);chip.setTextColor(selected?ON_PRIMARY:INK);chip.setBackground(LiquidGlass.chip(this,colors,selected,16));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(38),1);lp.setMargins(ti>0?dp(6):0,0,0,dp(8));types.addView(chip,lp);LiquidGlass.applyPressFeedback(chip);chip.setOnClickListener(v->{historyTypeFilter=opt[0];historyIndex=0;historyTop=0;render();});}
        }
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextColor(INK);search.setHintTextColor(MUTED);search.setTextSize(14);search.setHint(R.string.search_history);search.setBackground(LiquidGlass.inputField(this,colors,14));search.setPadding(dp(14),dp(8),dp(14),dp(8));search.setText(historyQuery);search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);content.addView(search,new LinearLayout.LayoutParams(-1,dp(46)));
        search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence x,int start,int count,int after){}public void onTextChanged(CharSequence x,int start,int before,int count){historyQuery=x.toString();historyIndex=0;historyTop=0;syncHandler.removeCallbacks(historySearch);syncHandler.postDelayed(historySearch,180);}public void afterTextChanged(android.text.Editable x){}});
        search.setOnEditorActionListener((v,action,event)->{if(action==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH){((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);return true;}return false;});
        List<String> ids=new ArrayList<>(),names=new ArrayList<>();ids.add("");names.add("All groups");for(int i=0;i<arr("groups").length();i++){JSONObject g=arr("groups").optJSONObject(i);ids.add(g.optString("id"));names.add(g.optString("name"));}if(!ids.contains(historyScope))historyScope="";
        Spinner scope=new Spinner(this);ArrayAdapter<String> groupAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);groupAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);scope.setAdapter(groupAdapter);scope.setSelection(ids.indexOf(historyScope));scope.setContentDescription("Filter history by group");content.addView(scope,new LinearLayout.LayoutParams(-1,dp(46)));scope.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int position,long id){if(!ids.get(position).equals(historyScope)){historyScope=ids.get(position);historyIndex=0;historyTop=0;updateHistoryRows();if(historyList!=null)historyList.setSelection(0);}}});
        historySummary=label(content,"",12,TEAL,true);historySummary.setPadding(dp(4),dp(2),dp(4),dp(4));
        historyEmpty=label(content,"",14,MUTED,false);historyList=new ListView(this);historyList.setDivider(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));historyList.setDividerHeight(0);historyList.setCacheColorHint(Color.TRANSPARENT);historyList.setClipToPadding(false);historyList.setPadding(0,dp(4),0,dp(12));historyAdapter=new LedgerHistoryAdapter(this,colors,me(),arr("users"));historyList.setAdapter(historyAdapter);content.addView(historyList,new LinearLayout.LayoutParams(-1,0,1));historyList.setOnItemClickListener((parent,v,position,id)->{LedgerHistoryAdapter.Row item=historyAdapter.getItem(position);JSONObject g=group(item.archive==null?item.expense.optString("groupId"):item.archive.optString("groupId"));if(g==null){toast("Refresh history to load this group.");return;}if(item.deleted())deletedDetail(g,item.archive);else expenseDetail(g,item.expense);});
        updateHistoryRows();historyList.post(()->{if(historyList!=null)historyList.setSelectionFromTop(historyIndex,historyTop);});
    }
    private boolean historyMatches(JSONObject e,String groupId,String groupName){
        String q=historyQuery.trim().toLowerCase(Locale.ROOT);
        boolean typeOk=true;
        if(historyMode.equals("entries")){
            boolean isPay=e.optString("mode").equals("payment");
            if(historyTypeFilter.equals("expense")&&isPay)typeOk=false;
            if(historyTypeFilter.equals("payment")&&!isPay)typeOk=false;
        }
        return typeOk&&(historyScope.isEmpty()||historyScope.equals(groupId))&&(q.isEmpty()||(e.optString("description")+" "+groupName+" "+e.optString("currency")+" "+e.optString("date")).toLowerCase(Locale.ROOT).contains(q));
    }
    private void updateHistoryRows(){
        if(historyAdapter==null)return;List<LedgerHistoryAdapter.Row> rows=new ArrayList<>();boolean trash=historyMode.equals("trash");
        Map<String,Long> sums=new TreeMap<>();
        if(trash){JSONArray deleted=recoveryHistory.optJSONArray("trash");if(deleted!=null)for(int i=0;i<deleted.length();i++){JSONObject t=deleted.optJSONObject(i),e=t.optJSONObject("expense");if(e==null||!RecoveryPolicy.available(t.optLong("deletedAtMillis"),System.currentTimeMillis()))continue;String groupId=t.optString("groupId"),groupName=t.optString("groupName");if(historyMatches(e,groupId,groupName)){String date=android.text.format.DateFormat.getMediumDateFormat(this).format(new Date(t.optLong("deletedAtMillis")));rows.add(new LedgerHistoryAdapter.Row(e,t,groupName,"Deleted "+date,t.optString("deletedAt")));}}}
        else for(int i=0;i<arr("expenses").length();i++){JSONObject e=arr("expenses").optJSONObject(i),g=group(e.optString("groupId"));String groupName=g==null?"Group":g.optString("name");if(historyMatches(e,e.optString("groupId"),groupName)){rows.add(new LedgerHistoryAdapter.Row(e,null,groupName,e.optString("date")+" · "+(e.optString("mode").equals("payment")?"Payment":e.optString("mode")),e.optString("date")+e.optString("createdAt")));String cur=e.optString("currency");sums.put(cur,sums.getOrDefault(cur,0L)+e.optLong("cents"));}}
        rows.sort((left,right)->right.sortKey.compareTo(left.sortKey));historyAdapter.submit(rows);
        if(historySummary!=null){
            if(rows.isEmpty()){historySummary.setVisibility(View.GONE);}
            else{
                StringBuilder s=new StringBuilder(rows.size()).append(rows.size()==1?" entry":" entries");
                if(!trash&&!sums.isEmpty()){s.append(" · ");int k=0;for(Map.Entry<String,Long> me:sums.entrySet()){if(k++>0)s.append(" + ");s.append(money(me.getValue(),me.getKey()));}}
                historySummary.setText(s.toString());historySummary.setVisibility(View.VISIBLE);
            }
        }
        boolean unavailable=trash&&recoveryHistory.has("recoveryAvailable")&&!recoveryHistory.optBoolean("recoveryAvailable");historyEmpty.setVisibility(rows.isEmpty()||unavailable?View.VISIBLE:View.GONE);historyEmpty.setText(unavailable?getString(R.string.recovery_rules_needed):trash?getString(R.string.deleted_empty):getString(R.string.history_empty));
    }
    private void deletedDetail(JSONObject g,JSONObject archived){
        JSONObject e=archived.optJSONObject("expense");if(e==null)return;LinearLayout body=column();label(body,e.optString("description"),22,INK,true);label(body,money(e.optLong("cents"),e.optString("currency")),28,TEAL,true);label(body,"Deleted by "+name(archived.optString("deletedBy")),14,MUTED,false);label(body,"Restoring returns the original split and recalculates everyone’s balances.",14,MUTED,false);AlertDialog d=form("Recently deleted",body);
        if(RecoveryPolicy.authorized(me(),e.optString("createdBy"),g.optString("ownerId"))&&RecoveryPolicy.available(archived.optLong("deletedAtMillis"),System.currentTimeMillis()))button(body,"Restore entry",()->call("POST","/groups/"+g.optString("id")+"/trash/"+archived.optString("id")+"/restore",obj(),data->{d.dismiss();if(undoExpense.equals(archived.optString("id"))&&undoGroup.equals(g.optString("id")))undoExpense="";updateUndoBanner();toast("Entry restored.");refresh();}));
        else label(body,"Only the original creator or group owner can restore an entry within 30 days of deletion.",14,MUTED,false);
    }
    private void editProfileDialog(){
        JSONObject user=state.optJSONObject("user");String currentName=user==null?"":user.optString("name");
        LinearLayout b=column();
        EditText nameField=input(b,"Display name",currentName,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        label(b,"Updates your name across your private profile and groups.",12,MUTED,false);
        AlertDialog d=form("Edit display name",b);
        button(b,"Save name",()->{
            String clean;try{clean=AuthSecurity.sanitizeName(nameField.getText().toString());}catch(IllegalArgumentException ex){nameField.setError(ex.getMessage());return;}
            call("POST","/auth/profile",obj("name",clean),data->{d.dismiss();toast("Display name updated.");refresh();});
        });
    }
    private void changePasswordDialog(){
        LinearLayout b=column();
        EditText currentPw=passwordField(b,"Current password");
        EditText newPw=passwordField(b,"New password (8+ characters)");
        attachStrengthMeter(b,newPw);
        EditText confirmPw=passwordField(b,"Confirm new password");
        AlertDialog d=form("Change password",b);
        button(b,"Update password",()->{
            String cur=currentPw.getText().toString(),next=newPw.getText().toString();
            if(cur.isEmpty()){currentPw.setError("Enter your current password");return;}
            try{AuthSecurity.validateNewPassword(next);}catch(IllegalArgumentException ex){newPw.setError(ex.getMessage());return;}
            try{AuthSecurity.validatePasswordMatch(next,confirmPw.getText().toString());}catch(IllegalArgumentException ex){confirmPw.setError(ex.getMessage());return;}
            call("POST","/auth/password",obj("currentPassword",cur,"newPassword",next),data->{d.dismiss();toast("Password updated.");});
        });
    }
    private void deleteAccountDialog(){
        LinearLayout b=column();
        label(b,"Deleting your account permanently removes your Firebase Auth login and private profile. Group expense records stay intact for other members.",13,ORANGE,false);
        if(api.hasPasswordProvider()){
            EditText currentPw=passwordField(b,"Confirm with your password");
            AlertDialog d=form("Delete account?",b);
            Button del=button(b,"Permanently delete account",()->{
                String cur=currentPw.getText().toString();
                if(cur.isEmpty()){currentPw.setError("Enter your password to confirm");return;}
                String oldUid=api.uid();
                call("POST","/auth/delete",obj("currentPassword",cur),data->{d.dismiss();clearAccountLocal(oldUid);toast("Account deleted.");render();});
            });
            del.setTextColor(Color.WHITE);del.setBackground(LiquidGlass.tintedRipple(this,colors,0xE8B91C1C,14,0x88FFAAAA));
        }else{
            AlertDialog d=form("Delete account?",b);
            label(b,"Tap below to re-verify with Google and confirm permanent deletion.",13,MUTED,false);
            Button del=button(b,"Re-verify with Google & delete",()->{d.dismiss();startGoogleSignIn(true);});
            del.setTextColor(Color.WHITE);del.setBackground(LiquidGlass.tintedRipple(this,colors,0xE8B91C1C,14,0x88FFAAAA));
        }
    }
    private void account() {
        label(content,"Your account",28,INK,true);JSONObject user=state.optJSONObject("user");
        LinearLayout c=card(content);
        LinearLayout topRow=row();c.addView(topRow);
        avatar(topRow,user==null?"?":user.optString("name"),false);
        LinearLayout topCopy=column();topCopy.setPadding(dp(14),0,0,0);topRow.addView(topCopy,new LinearLayout.LayoutParams(0,-2,1));
        label(topCopy,user==null?"Loading…":user.optString("name"),21,INK,true);
        label(topCopy,user==null?"":user.optString("email"),13,MUTED,false);
        label(c,"Verified · "+api.providersLabel(),12,TEAL,true);
        TextView uidRow=label(c,"Account ID: "+AuthSecurity.shortUid(api.uid())+" (tap to copy)",12,MUTED,false);
        uidRow.setOnClickListener(v->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("SplitLedger Account ID",api.uid()));toast("Account ID copied.");});

        LinearLayout sec=card(content);
        label(sec,"SECURITY & ACCOUNT",11,MUTED,true);
        secondaryButton(sec,"Edit display name",this::editProfileDialog);
        if(api.hasPasswordProvider())secondaryButton(sec,"Change password",this::changePasswordDialog);
        boolean lockedOn=appLockEnabled();
        secondaryButton(sec,"App lock (PIN / Biometrics): "+(lockedOn?"On":"Off"),()->{
            if(!lockedOn&&!deviceSecure()){toast("Set up a phone PIN, pattern, or fingerprint in Android Settings first.");return;}
            prefs.edit().putBoolean("app-lock-"+api.uid(),!lockedOn).apply();
            toast(!lockedOn?"App lock enabled.":"App lock disabled.");
            render();
        });
        String appCheckText=BuildConfig.APP_CHECK_ENABLED?(AppCheckInit.isActive()?"Active":"Configured"):"Optional (see SETUP.md)";
        label(sec,"Firebase App Check: "+appCheckText,12,MUTED,false);

        LinearLayout prefsCard=card(content);
        label(prefsCard,"PREFERENCES & DATA",11,MUTED,true);
        secondaryButton(prefsCard,"Appearance: "+UiTheme.choice(this),this::chooseTheme);
        secondaryButton(prefsCard,"Export all expenses (CSV)",()->exportExpensesCsv(""));
        button(prefsCard,"Notifications & reminders",()->NotificationSettings.show(this,state));
        secondaryButton(prefsCard,"Refresh all data",this::refresh);

        button(content,"Sign out",()->new AlertDialog.Builder(this).setTitle("Sign out?").setMessage("Your groups will be here when you sign in again.").setNegativeButton("Stay",null).setPositiveButton("Sign out",(d,w)->{String oldUid=api.uid();call("POST","/auth/logout",obj(),data->{clearAccountLocal(oldUid);render();});}).show());
        Button delBtn=secondaryButton(content,"Delete account",this::deleteAccountDialog);
        delBtn.setTextColor(ORANGE);
        label(content,"SplitLedger v"+BuildConfig.VERSION_NAME+" · Android 7.0+\nNo advertisements. No subscriptions.",12,MUTED,false);
    }
    private void chooseTheme(){String[] choices={"Follow system","Light","Dark"},keys={"system","light","dark"};int selected=Arrays.asList(keys).indexOf(UiTheme.choice(this));new AlertDialog.Builder(this).setTitle("Appearance").setSingleChoiceItems(choices,Math.max(0,selected),(dialog,which)->{dialog.dismiss();UiTheme.save(this,keys[which]);}).setNegativeButton("Cancel",null).show();}
    @Override public void onBackPressed() { if(page.equals("History")&&!historyReturnGroup.isEmpty()){selectedGroup=group(historyReturnGroup)==null?"":historyReturnGroup;historyReturnGroup="";page="Groups";render();}else if(!selectedGroup.isEmpty()){selectedGroup="";render();}else if(!page.equals("Groups")){page="Groups";render();}else super.onBackPressed(); }
}
