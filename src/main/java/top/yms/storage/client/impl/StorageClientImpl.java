package top.yms.storage.client.impl;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import top.yms.storage.client.StorageClient;
import top.yms.storage.em.MsgCd;
import top.yms.storage.em.StorageClientErrorCode;
import top.yms.storage.em.StorageClientException;
import top.yms.storage.entity.BaseResponse;
import top.yms.storage.entity.ChunkInitResp;
import top.yms.storage.entity.DeleteResp;
import top.yms.storage.entity.FileMetaVo;
import top.yms.storage.entity.PreviewTextResp;
import top.yms.storage.entity.UploadResp;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

public class StorageClientImpl implements StorageClient {

    private static final Logger log = LoggerFactory.getLogger(StorageClientImpl.class);
    private final FileClient fileClient;

    public StorageClientImpl(FileClient fileClient) {
        this.fileClient = fileClient;
    }

    @Override
    public UploadResp upload(File file) {
        try {
            return fileClient.upload(file).getData();
        } catch (IOException e) {
            log.error("upload error", e);
            throw new StorageClientException(StorageClientErrorCode.E_205001);
        }
    }

    @Override
    public UploadResp upload(InputStream is, String fileName) {
        try {
            return fileClient.upload(is, fileName).getData();
        } catch (IOException e) {
            log.error("upload stream error", e);
            throw new StorageClientException(StorageClientErrorCode.E_205001);
        }
    }

    @Override
    public FileMetaVo getFileMetaInfo(String fileId) {
        try {
            BaseResponse<FileMetaVo> fileMetaInfo = fileClient.getFileMetaInfo(fileId);
            if (MsgCd.FAILED.getCode().equals(fileMetaInfo.getCode())) {
                return null;
            }
            return fileMetaInfo.getData();
        } catch (IOException e) {
            log.error("getFileMetaInfo error", e);
            throw new StorageClientException(StorageClientErrorCode.E_205003);
        }
    }

    @Override
    public InputStream getFileStream(String fileId) {
        try {
            return fileClient.getInputStream(fileId);
        } catch (IOException e) {
            log.error("getFileStream error", e);
            throw new StorageClientException(StorageClientErrorCode.E_205002);
        }
    }

    @Override
    public void destroy(String fileId) {
        BaseResponse<DeleteResp> delRsp;
        try {
            delRsp = fileClient.delete(fileId);
        } catch (Exception e) {
            log.error("destroy error", e);
            throw new StorageClientException(StorageClientErrorCode.E_205005);
        }
        if (MsgCd.FAILED.getCode().equals(delRsp.getCode())) {
            throw new StorageClientException(StorageClientErrorCode.E_205005);
        }
        log.debug("fileId={} , destroy resp={}", fileId, delRsp);
    }

    // ==================== v2 新增能力 ====================

    @Override
    public ChunkInitResp initChunkUpload(String fileName, long fileSize, long chunkSize, String md5) {
        try {
            return fileClient.initChunk(fileName, fileSize, chunkSize, md5).getData();
        } catch (IOException e) {
            log.error("initChunkUpload error, fileName={}", fileName, e);
            throw new StorageClientException(StorageClientErrorCode.E_205006);
        }
    }

    @Override
    public List<Integer> chunkStatus(String sessionId) {
        try {
            return fileClient.chunkStatus(sessionId).getData();
        } catch (IOException e) {
            log.error("chunkStatus error, sessionId={}", sessionId, e);
            throw new StorageClientException(StorageClientErrorCode.E_205007);
        }
    }

    @Override
    public void uploadChunk(String sessionId, int chunkIndex, InputStream part, long partSize) {
        try {
            BaseResponse<Object> resp = fileClient.uploadChunk(sessionId, chunkIndex, part, partSize);
            if (MsgCd.FAILED.getCode().equals(resp.getCode())) {
                throw new StorageClientException(StorageClientErrorCode.E_205007);
            }
        } catch (IOException e) {
            log.error("uploadChunk error, sessionId={}, chunkIndex={}", sessionId, chunkIndex, e);
            throw new StorageClientException(StorageClientErrorCode.E_205007);
        }
    }

    @Override
    public UploadResp completeChunkUpload(String sessionId) {
        try {
            BaseResponse<UploadResp> resp = fileClient.completeChunk(sessionId);
            if (MsgCd.FAILED.getCode().equals(resp.getCode())) {
                throw new StorageClientException(StorageClientErrorCode.E_205008);
            }
            return resp.getData();
        } catch (IOException e) {
            log.error("completeChunkUpload error, sessionId={}", sessionId, e);
            throw new StorageClientException(StorageClientErrorCode.E_205008);
        }
    }

    @Override
    public void abortChunkUpload(String sessionId) {
        try {
            fileClient.abortChunk(sessionId);
        } catch (IOException e) {
            log.error("abortChunkUpload error, sessionId={}", sessionId, e);
            throw new StorageClientException(StorageClientErrorCode.E_205008);
        }
    }

    @Override
    public InputStream getFileStreamRange(String fileId, long start, long end) {
        try {
            return fileClient.getRangeStream(fileId, start, end);
        } catch (IOException e) {
            log.error("getFileStreamRange error, fileId={}", fileId, e);
            throw new StorageClientException(StorageClientErrorCode.E_205009);
        }
    }

    @Override
    public InputStream getThumbnail(String fileId, int size) {
        try {
            return fileClient.getThumbnailStream(fileId, size);
        } catch (IOException e) {
            log.error("getThumbnail error, fileId={}", fileId, e);
            throw new StorageClientException(StorageClientErrorCode.E_205010);
        }
    }

    @Override
    public PreviewTextResp getPreviewText(String fileId) {
        try {
            return fileClient.getPreviewText(fileId).getData();
        } catch (IOException e) {
            log.error("getPreviewText error, fileId={}", fileId, e);
            throw new StorageClientException(StorageClientErrorCode.E_205011);
        }
    }
}
