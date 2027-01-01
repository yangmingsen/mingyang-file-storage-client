# mingyang-file-storage-client

文件存储服务的 Java 8 客户端 SDK，用于替代旧工程 `file-storage/storage-sdk`（1.0.2）。
以 **Java 8 字节码** 编译，供 Java 8 / Java 21 两类调用方（Spring Boot 2 / Spring Boot 3）统一引入，做到**业务代码零改动、仅替换 Maven 坐标**。

- Maven 坐标：`top.yms.storage:mingyang-file-storage-client:1.0.0`
- 编译级别：`maven.compiler.release = 8`（class major version 52）
- HTTP 实现：JDK `HttpURLConnection` + Jackson，无第三方 HTTP 客户端依赖

## 快速接入

### 1. 引入依赖

```xml
<dependency>
    <groupId>top.yms.storage</groupId>
    <artifactId>mingyang-file-storage-client</artifactId>
    <version>1.0.0</version>
</dependency>
```

本地开发可先执行 `mvn clean install` 安装到本地仓库。

### 2. 配置

沿用旧版配置前缀 `storage.client`，无需改动任何 key：

```yaml
storage:
  client:
    host: api.filestoragetest.yms.top   # 或 localhost
    port: 8005
    sysId: A005_DEV
    token: <授权系统 auth_token>
    connectTimeoutMs: 10000             # 可选，默认 10000
    readTimeoutMs: 300000               # 可选，默认 300000（大文件）
```

> `host` 也支持直接填域名；此时 `getBaseUrl()` 生成 `http://<host>:<port>`。若已通过 nginx 用域名直连 80 端口，可填 `host: api.filestoragetest.yms.top`、`port: 80`。

### 3. 注入使用

```java
@Autowired
private StorageClient storageClient;

UploadResp up = storageClient.upload(new File("a.txt"));
// 或流式上传
UploadResp up2 = storageClient.upload(inputStream, "a.txt");

FileMetaVo meta = storageClient.getFileMetaInfo(up.getFileId());
try (InputStream in = storageClient.getFileStream(up.getFileId())) {
    // 读取文件内容（调用方负责关闭流）
}
storageClient.destroy(up.getFileId());
```

**兼容 Spring Boot 2 与 3**：本 jar 同时提供
- `META-INF/spring.factories`（Boot 2 自动装配）
- `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`（Boot 3 自动装配）

因此调用方无需手写 `@Import(StorageClientAutoConfiguration.class)`（例如 `mingyang-note-server` 中旧版的手动补丁可移除）。若容器中已存在自定义 `StorageClient` Bean，`@ConditionalOnMissingBean` 会让自动装配让位。

## API 一览

| 方法 | 说明 | 对应后端接口 |
|---|---|---|
| `UploadResp upload(File)` | 上传文件，以文件名作为原始名 | `POST /file/storage/upload` |
| `UploadResp upload(InputStream, String fileName)` | 流式上传 | `POST /file/storage/upload` |
| `FileMetaVo getFileMetaInfo(String fileId)` | 查元数据；后端返回 `999999` 时返回 `null` | `GET /file/storage/get-meta-info/{id}` |
| `InputStream getFileStream(String fileId)` | 取文件流（需调用方关闭） | `GET /file/storage/preview/{id}` |
| `void destroy(String fileId)` | 软删除文件（移入回收站）；失败抛 `StorageClientException` | `DELETE /file/storage/delete/{id}` |

### v2 新增能力（均以 `default` 方法提供，向后兼容）

| 方法 | 说明 |
|---|---|
| `ChunkInitResp initChunkUpload(name, size, chunkSize, md5)` | 分片初始化，md5 命中秒传时 `instant=true` |
| `List<Integer> chunkStatus(sessionId)` | 查询已上传分片（断点续传） |
| `void uploadChunk(sessionId, index, part, partSize)` | 上传单个分片（幂等） |
| `UploadResp completeChunkUpload(sessionId)` | 合并分片 |
| `void abortChunkUpload(sessionId)` | 取消会话 |
| `UploadResp uploadLarge(File, long chunkSize)` | **一键大文件分片上传**（自动 MD5 秒传 + 断点续传 + 合并） |
| `InputStream getFileStreamRange(id, start, end)` | Range 断点下载流 |
| `InputStream getThumbnail(id, size)` | 缩略图流（图片/PDF） |
| `PreviewTextResp getPreviewText(id)` | 文档文本预览 |
| `static String computeFileMd5(File)` | 工具方法：计算文件 MD5 |

新增 DTO：`ChunkInitResp`、`PreviewTextResp`；异常码扩展 `205006`~`205011`。

响应 DTO：`BaseResponse<T>`（`000000` 成功 / `999999` 失败）、`UploadResp`（`fileId`/`downloadUrl`/`viewUrl`）、`DeleteResp`、`FileMetaVo`（含 `absolutePath`）。
异常：`StorageClientException` + `StorageClientErrorCode`（`205001`~`205005`）。

## 构建

```bash
mvn clean install
```

`verify` 阶段会附加 sources jar（`maven-source-plugin`）。`spring-boot` 与 `spring-boot-autoconfigure` 为 `provided` 作用域，由引入方的 Spring Boot 运行时提供，避免版本冲突。

## 设计说明

详见 [docs/DESIGN.md](docs/DESIGN.md)。
