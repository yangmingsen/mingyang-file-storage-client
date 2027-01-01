package top.yms.storage.client;

import top.yms.storage.entity.ChunkInitResp;
import top.yms.storage.entity.FileMetaVo;
import top.yms.storage.entity.PreviewTextResp;
import top.yms.storage.entity.UploadResp;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 文件存储客户端接口，与旧版 storage-sdk 1.0.2 保持完全一致。
 * v2 新增能力均以 default 方法提供，未升级实现的调用方不受影响。
 */
public interface StorageClient {

    /** 上传一个文件 */
    UploadResp upload(File file);

    UploadResp upload(InputStream is, String fileName);

    FileMetaVo getFileMetaInfo(String fileId);

    InputStream getFileStream(String fileId);

    void destroy(String fileId);

    /** 分片上传：初始化会话（md5 命中秒传时 instant=true 且 uploadResp 有值） */
    default ChunkInitResp initChunkUpload(String fileName, long fileSize, long chunkSize, String md5) {
        throw new UnsupportedOperationException();
    }

    /** 分片上传：查询已上传分片序号（断点续传） */
    default List<Integer> chunkStatus(String sessionId) {
        throw new UnsupportedOperationException();
    }

    /** 分片上传：上传单个分片（0-based），支持幂等重传 */
    default void uploadChunk(String sessionId, int chunkIndex, InputStream part, long partSize) {
        throw new UnsupportedOperationException();
    }

    /** 分片上传：合并全部分片，返回 UploadResp */
    default UploadResp completeChunkUpload(String sessionId) {
        throw new UnsupportedOperationException();
    }

    /** 分片上传：取消会话并清理临时文件 */
    default void abortChunkUpload(String sessionId) {
        throw new UnsupportedOperationException();
    }

    /** Range 断点下载：返回 [start, end] 字节范围的流（调用方负责关闭） */
    default InputStream getFileStreamRange(String fileId, long start, long end) {
        throw new UnsupportedOperationException();
    }

    /** 缩略图（图片/PDF），不支持的类型会抛异常（调用方负责关闭流） */
    default InputStream getThumbnail(String fileId, int size) {
        throw new UnsupportedOperationException();
    }

    /** 文档文本预览（纯文本/PDF/Office） */
    default PreviewTextResp getPreviewText(String fileId) {
        throw new UnsupportedOperationException();
    }

    /**
     * 大文件一键分片上传（自动计算 MD5 秒传 + 断点续传 + 合并）。
     * @param file 待上传文件
     * @param chunkSize 分片字节数（如 5 * 1024 * 1024）
     */
    default UploadResp uploadLarge(File file, long chunkSize) {
        try {
            if (!file.exists()) throw new IllegalArgumentException("file not exists: " + file);
            long size = file.length();
            String md5 = computeFileMd5(file);
            ChunkInitResp init = initChunkUpload(file.getName(), size, chunkSize, md5);
            if (init != null && init.isInstant() && init.getUploadResp() != null) {
                return init.getUploadResp();
            }
            String sessionId = init.getSessionId();
            Set<Integer> done = new HashSet<>(chunkStatus(sessionId));
            int total = init.getTotalChunks();
            byte[] buf = new byte[8192];
            try (InputStream in = new FileInputStream(file)) {
                for (int i = 0; i < total; i++) {
                    long start = (long) i * chunkSize;
                    long len = Math.min(chunkSize, size - start);
                    if (done.contains(i)) {
                        skipFully(in, len);
                        continue;
                    }
                    // 以限定长度的流式视图发送单个分片，避免整片入内存也避免重复读文件
                    uploadChunk(sessionId, i, new LimitedInputStream(in, len), len);
                }
            }
            return completeChunkUpload(sessionId);
        } catch (Exception e) {
            throw new RuntimeException("uploadLarge failed: " + e.getMessage(), e);
        }
    }

    /** 计算文件 MD5（十六进制小写） */
    static String computeFileMd5(File file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] buf = new byte[8192];
        try (InputStream in = new FileInputStream(file)) {
            int n;
            while ((n = in.read(buf)) != -1) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) {
            String hex = Integer.toHexString(0xff & b);
            if (hex.length() == 1) sb.append('0');
            sb.append(hex);
        }
        return sb.toString();
    }

    /** 跳过输入流的指定字节数 */
    static void skipFully(InputStream in, long n) throws java.io.IOException {
        long remain = n;
        byte[] buf = new byte[8192];
        while (remain > 0) {
            int r = in.read(buf, 0, (int) Math.min(buf.length, remain));
            if (r < 0) break;
            remain -= r;
        }
    }

    /** 限定只读取底层流的前 limit 字节，用于流式发送单个分片 */
    class LimitedInputStream extends java.io.FilterInputStream {
        private long remaining;
        LimitedInputStream(InputStream in, long limit) {
            super(in);
            this.remaining = limit;
        }
        @Override
        public int read() throws java.io.IOException {
            if (remaining <= 0) return -1;
            int b = super.read();
            if (b >= 0) remaining--;
            return b;
        }
        @Override
        public int read(byte[] b, int off, int len) throws java.io.IOException {
            if (remaining <= 0) return -1;
            int r = super.read(b, off, (int) Math.min(len, remaining));
            if (r > 0) remaining -= r;
            return r;
        }
        @Override
        public void close() {
            // 底层文件流由 uploadLarge 统一关闭，此处不关闭以免影响后续分片
        }
    }
}
