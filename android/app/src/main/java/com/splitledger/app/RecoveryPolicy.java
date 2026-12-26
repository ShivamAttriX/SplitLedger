package com.splitledger.app;

final class RecoveryPolicy {
    static final long WINDOW_MILLIS=30L*24*60*60*1000;
    static boolean available(long deletedAt,long now){return deletedAt>0&&now>=deletedAt&&now-deletedAt<WINDOW_MILLIS;}
    static boolean authorized(String userId,String creatorId,String ownerId){return userId!=null&&!userId.isEmpty()&&(userId.equals(creatorId)||userId.equals(ownerId));}
}
