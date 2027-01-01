package top.yms.storage.constants;

/**
 * 文件存储服务与客户端共享的请求头及返回码常量。
 * 保持与旧版 storage-common 完全一致，确保调用方零改动。
 */
public class StorageConstants {
    public static final String SUCCESS_CODE = "000000";
    public static final String FAILED_CODE = "999999";

    public static final String DATE_STRATEGY = "DATE";
    public static final String HASH_STRATEGY = "HASH";
    public static final String RING_STRATEGY = "RING";

    public static final String REQ_TOKEN = "token";
    public static final String REQ_ID = "reqId";
    public static final String SYS_ID = "sysId";

    /** 服务端请求作用域属性名：系统标识 / 请求标识 */
    public static final String ATTR_SYS_ID = "storage.sysId";
    public static final String ATTR_REQ_ID = "storage.reqId";
}
