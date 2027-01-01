package top.yms.storage.em;

public enum StorageClientErrorCode implements ErrorCode {
    E_205001(205001, "upload fail"),
    E_205002(205002, "获取文件流失败"),
    E_205003(205003, "获取meta信息失败"),
    E_205004(205004, "未找到fileMeta信息"),
    E_205005(205005, "删除file失败"),
    E_205006(205006, "分片上传初始化失败"),
    E_205007(205007, "分片上传失败"),
    E_205008(205008, "分片合并失败"),
    E_205009(205009, "Range下载失败"),
    E_205010(205010, "获取缩略图失败"),
    E_205011(205011, "文档文本预览失败"),
    ;

    private int code;
    private String desc;

    StorageClientErrorCode(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    @Override
    public int getCode() {
        return code;
    }

    @Override
    public String getDesc() {
        return desc;
    }
}
