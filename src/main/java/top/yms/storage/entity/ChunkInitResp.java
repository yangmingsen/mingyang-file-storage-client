package top.yms.storage.entity;

import java.util.List;

/** 分片上传初始化响应 */
public class ChunkInitResp {
    private boolean instant;
    private String sessionId;
    private Integer totalChunks;
    private Long chunkSize;
    private List<Integer> uploadedChunks;
    private UploadResp uploadResp;

    public boolean isInstant() { return instant; }
    public void setInstant(boolean instant) { this.instant = instant; }
    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }
    public Integer getTotalChunks() { return totalChunks; }
    public void setTotalChunks(Integer totalChunks) { this.totalChunks = totalChunks; }
    public Long getChunkSize() { return chunkSize; }
    public void setChunkSize(Long chunkSize) { this.chunkSize = chunkSize; }
    public List<Integer> getUploadedChunks() { return uploadedChunks; }
    public void setUploadedChunks(List<Integer> uploadedChunks) { this.uploadedChunks = uploadedChunks; }
    public UploadResp getUploadResp() { return uploadResp; }
    public void setUploadResp(UploadResp uploadResp) { this.uploadResp = uploadResp; }
}
