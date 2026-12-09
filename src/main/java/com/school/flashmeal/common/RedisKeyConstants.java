package com.school.flashmeal.common;

public class RedisKeyConstants {

    /** 登录 token 前缀，完整 key 形如：login:token:userId:<id> */
    public static final String LOGIN_TOKEN_USERID = "login:token:userId:";

    /** AI 会话消息前缀，完整 key 形如：ai:conv:messages:<conversationId> */
    public static final String AI_CONV_MESSAGES = "ai:conv:messages:";

    /** AI 会话归属前缀，完整 key 形如：ai:conv:owner:<conversationId> */
    public static final String AI_CONV_OWNER = "ai:conv:owner:";

    /** AI 待确认订单前缀，完整 key 形如：ai:order:pending:<userId>:<conversationId> */
    public static final String AI_ORDER_PENDING = "ai:order:pending:";

    /** AI 每分钟限流前缀，完整 key 形如：ai:rate:user:<userId>:<分钟时间戳> */
    public static final String AI_RATE_LIMIT = "ai:rate:user:";

}
