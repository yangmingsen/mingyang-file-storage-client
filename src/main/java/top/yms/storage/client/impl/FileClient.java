package top.yms.storage.client.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import top.yms.storage.constants.StorageConstants;
import top.yms.storage.entity.BaseResponse;
import top.yms.storage.entity.ChunkInitResp;
import top.yms.storage.entity.DeleteResp;
import top.yms.storage.entity.FileMetaVo;
import top.yms.storage.entity.PreviewTextResp;
import top.yms.storage.entity.UploadResp;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

/**
 * 基于 JDK HttpURLConnection 的 HTTP 客户端，零第三方 HTTP 依赖。
 * 请求路径、请求头、multipart 格式与旧版 storage-sdk 1.0.2 完全一致。
 */
public class FileClient {

    private static final int DEFAULT_CONNECT_TIMEOUT_MS = 10000;
    private static final int DEFAULT_READ_TIMEOUT_MS = 300000;

    private final String serverUrl;
    private final String token;
    private final String sysId;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;
    private final ObjectMapper mapper;

    public FileClient(String serverUrl, String token, String sysId) {
        this(serverUrl, token, sysId, DEFAULT_CONNECT_TIMEOUT_MS, DEFAULT_READ_TIMEOUT_MS);
    }

    public FileClient(String serverUrl, String token, String sysId,
                      int connectTimeoutMs, int readTimeoutMs) {
        this.serverUrl = serverUrl + "/file/storage/";
        this.token = token;
        this.sysId = sysId;
        this.connectTimeoutMs = connectTimeoutMs;
        this.readTimeoutMs = readTimeoutMs;
        this.mapper = new ObjectMapper();
        this.mapper.registerModule(new JavaTimeModule());
        this.mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    private String getReqId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private void setCommonHeaders(HttpURLConnection conn) {
        if (token != null) {
            conn.setRequestProperty(StorageConstants.REQ_TOKEN, token);
        }
        conn.setRequestProperty(StorageConstants.REQ_ID, getReqId());
        if (sysId != null) {
            conn.setRequestProperty(StorageConstants.SYS_ID, sysId);
        }
        conn.setRequestProperty("Accept", "application/json");
    }

    private HttpURLConnection openConnection(String path, String method, boolean doOutput) throws IOException {
        URL url = new URL(serverUrl + path);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(connectTimeoutMs);
        conn.setReadTimeout(readTimeoutMs);
        conn.setDoOutput(doOutput);
        setCommonHeaders(conn);
        return conn;
    }

    @FunctionalInterface
    private interface RequestBodyWriter {
        void write(OutputStream out) throws IOException;
    }

    private <T> BaseResponse<T> doRequest(String path, String method, RequestBodyWriter bodyWriter,
                                          TypeReference<BaseResponse<T>> typeRef) throws IOException {
        HttpURLConnection conn = openConnection(path, method, bodyWriter != null);
        if (bodyWriter != null) {
            try (OutputStream out = conn.getOutputStream()) {
                bodyWriter.write(out);
            }
        }
        int responseCode = conn.getResponseCode();
        if (responseCode != 200) {
            throw new IOException("Request failed: HTTP " + responseCode);
        }
        try (InputStream is = conn.getInputStream();
             BufferedReader reader = new BufferedReader(
                     new InputStreamReader(is, StandardCharsets.UTF_8))) {
            return mapper.readValue(reader, typeRef);
        } finally {
            conn.disconnect();
        }
    }

    public BaseResponse<FileMetaVo> getFileMetaInfo(String fileId) throws IOException {
        return doRequest("get-meta-info/" + fileId, "GET", null,
                new TypeReference<BaseResponse<FileMetaVo>>() {});
    }

    public BaseResponse<DeleteResp> delete(String fileId) throws IOException {
        return doRequest("delete/" + fileId, "DELETE", null,
                new TypeReference<BaseResponse<DeleteResp>>() {});
    }

    public BaseResponse<UploadResp> upload(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            return upload(in, file.getName());
        }
    }

    public BaseResponse<UploadResp> upload(InputStream input, String fileName) throws IOException {
        String boundary = UUID.randomUUID().toString();
        HttpURLConnection conn = openConnection("upload", "POST", true);
        conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

        String contentType = Files.probeContentType(Paths.get(fileName));
        if (contentType == null) {
            contentType = "application/octet-stream";
        }
        String safeFileName = fileName.replace("\r", "").replace("\n", "").replace("\"", "'");
        try (OutputStream out = conn.getOutputStream()) {
            out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + safeFileName + "\"\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            byte[] buffer = new byte[8192];
            int len;
            while ((len = input.read(buffer)) != -1) {
                out.write(buffer, 0, len);
            }
            out.write("\r\n".getBytes(StandardCharsets.UTF_8));
            out.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        } finally {
            input.close();
        }
        int responseCode = conn.getResponseCode();
        if (responseCode == 200) {
            try (InputStream is = conn.getInputStream();
                 BufferedReader reader = new BufferedReader(
                         new InputStreamReader(is, StandardCharsets.UTF_8))) {
                return mapper.readValue(reader, new TypeReference<BaseResponse<UploadResp>>() {});
            } finally {
                conn.disconnect();
            }
        } else {
            throw new IOException("Upload failed with code: " + responseCode);
        }
    }

    public void download(String fileId, File targetFile) throws IOException {
        HttpURLConnection conn = openConnection("download/" + fileId, "GET", false);
        int responseCode = conn.getResponseCode();
        if (responseCode != 200) {
            throw new IOException("Download failed: HTTP " + responseCode);
        }
        try (InputStream in = conn.getInputStream();
             FileOutputStream out = new FileOutputStream(targetFile)) {
            byte[] buffer = new byte[8192];
            int len;
            while ((len = in.read(buffer)) != -1) {
                out.write(buffer, 0, len);
            }
        } finally {
            conn.disconnect();
        }
    }

    public void preview(String fileId, OutputStream outputStream) throws IOException {
        HttpURLConnection conn = openConnection("preview/" + fileId, "GET", false);
        int responseCode = conn.getResponseCode();
        if (responseCode != 200) {
            throw new IOException("Preview failed: HTTP " + responseCode);
        }
        try (InputStream in = conn.getInputStream()) {
            byte[] buffer = new byte[8192];
            int len;
            while ((len = in.read(buffer)) != -1) {
                outputStream.write(buffer, 0, len);
            }
        } finally {
            conn.disconnect();
        }
    }

    /** 调用方负责关闭返回的 InputStream */
    public InputStream getInputStream(String fileId) throws IOException {
        HttpURLConnection conn = openConnection("preview/" + fileId, "GET", false);
        int responseCode = conn.getResponseCode();
        if (responseCode != 200) {
            throw new IOException("Preview failed: HTTP " + responseCode);
        }
        return conn.getInputStream();
    }

    // ==================== v2 新增能力 ====================

    /** 发送 JSON 请求体（用于分片 init 等） */
    private <T> BaseResponse<T> doJsonRequest(String path, String method, String json,
                                              TypeReference<BaseResponse<T>> typeRef) throws IOException {
        HttpURLConnection conn = openConnection(path, method, json != null);
        if (json != null) {
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            try (OutputStream out = conn.getOutputStream()) {
                out.write(json.getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = conn.getResponseCode();
        if (code != 200) {
            throw new IOException("Request failed: HTTP " + code);
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            return mapper.readValue(reader, typeRef);
        } finally {
            conn.disconnect();
        }
    }

    private String encode(String s) {
        try {
            return java.net.URLEncoder.encode(String.valueOf(s), StandardCharsets.UTF_8.name());
        } catch (java.io.UnsupportedEncodingException e) {
            return String.valueOf(s);
        }
    }

    public BaseResponse<ChunkInitResp> initChunk(String fileName, long fileSize, long chunkSize,
                                                 String md5) throws IOException {
        StringBuilder json = new StringBuilder();
        json.append("{\"fileName\":\"").append(escapeJson(fileName)).append('"');
        json.append(",\"fileSize\":").append(fileSize);
        json.append(",\"chunkSize\":").append(chunkSize);
        if (md5 != null && !md5.isEmpty()) {
            json.append(",\"md5\":\"").append(escapeJson(md5)).append('"');
        }
        json.append('}');
        return doJsonRequest("chunk/init", "POST", json.toString(),
                new TypeReference<BaseResponse<ChunkInitResp>>() {});
    }

    public BaseResponse<java.util.List<Integer>> chunkStatus(String sessionId) throws IOException {
        return doRequest("chunk/status?sessionId=" + encode(sessionId), "GET", null,
                new TypeReference<BaseResponse<java.util.List<Integer>>>() {});
    }

    public BaseResponse<Object> uploadChunk(String sessionId, int chunkIndex,
                                            InputStream part, long partSize) throws IOException {
        String boundary = UUID.randomUUID().toString();
        String path = "chunk/upload?sessionId=" + encode(sessionId) + "&chunkIndex=" + chunkIndex;
        HttpURLConnection conn = openConnection(path, "POST", true);
        conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
        try (OutputStream out = conn.getOutputStream()) {
            out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"chunk_" + chunkIndex + "\"\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            out.write("Content-Type: application/octet-stream\r\n\r\n".getBytes(StandardCharsets.UTF_8));
            byte[] buffer = new byte[8192];
            int len;
            while ((len = part.read(buffer)) != -1) {
                out.write(buffer, 0, len);
            }
            out.write("\r\n".getBytes(StandardCharsets.UTF_8));
            out.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        } finally {
            part.close();
        }
        int code = conn.getResponseCode();
        try {
            if (code != 200) throw new IOException("Chunk upload failed: HTTP " + code);
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                return mapper.readValue(reader, new TypeReference<BaseResponse<Object>>() {});
            }
        } finally {
            conn.disconnect();
        }
    }

    public BaseResponse<UploadResp> completeChunk(String sessionId) throws IOException {
        return doRequest("chunk/complete?sessionId=" + encode(sessionId), "POST", null,
                new TypeReference<BaseResponse<UploadResp>>() {});
    }

    public BaseResponse<Object> abortChunk(String sessionId) throws IOException {
        return doRequest("chunk/abort?sessionId=" + encode(sessionId), "DELETE", null,
                new TypeReference<BaseResponse<Object>>() {});
    }

    /** Range 下载，返回 206 响应流（调用方负责关闭） */
    public InputStream getRangeStream(String fileId, long start, long end) throws IOException {
        HttpURLConnection conn = openConnection("download/" + encode(fileId), "GET", false);
        conn.setRequestProperty("Range", "bytes=" + start + "-" + end);
        int code = conn.getResponseCode();
        if (code != 206 && code != 200) {
            throw new IOException("Range download failed: HTTP " + code);
        }
        return conn.getInputStream();
    }

    /** 缩略图流（调用方负责关闭） */
    public InputStream getThumbnailStream(String fileId, int size) throws IOException {
        HttpURLConnection conn = openConnection("thumbnail/" + encode(fileId) + "?size=" + size, "GET", false);
        int code = conn.getResponseCode();
        if (code != 200) {
            throw new IOException("Thumbnail failed: HTTP " + code);
        }
        return conn.getInputStream();
    }

    public BaseResponse<PreviewTextResp> getPreviewText(String fileId) throws IOException {
        return doRequest("preview-text/" + encode(fileId), "GET", null,
                new TypeReference<BaseResponse<PreviewTextResp>>() {});
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\r", "").replace("\n", "");
    }
}
