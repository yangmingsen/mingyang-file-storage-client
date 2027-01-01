package top.yms.storage.entity;

/** 文档文本预览响应 */
public class PreviewTextResp {
    private String fileId;
    private String name;
    private String type;
    private String content;
    private boolean truncated;
    private boolean supported;

    public String getFileId() { return fileId; }
    public void setFileId(String fileId) { this.fileId = fileId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public boolean isTruncated() { return truncated; }
    public void setTruncated(boolean truncated) { this.truncated = truncated; }
    public boolean isSupported() { return supported; }
    public void setSupported(boolean supported) { this.supported = supported; }
}
