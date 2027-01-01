# mingyang-file-storage-client 设计与实现

## 1. 定位与目标

本工程是旧 `file-storage/storage-sdk`（1.0.2）的替代实现，目标有三：

1. **Java 8 兼容**：以 `--release 8` 产出字节码（major version 52），使 Java 8 调用方（`task-view-server` / Boot 2.3.6）与 Java 21 调用方（`mingyang-note-server` / Boot 3.5.16）都能引入。
2. **契约零漂移**：包名 `top.yms.storage.*`、`StorageClient` 接口签名、DTO 字段、配置前缀 `storage.client`、请求头 `token/reqId/sysId`、响应码 `000000/999999` 与旧版完全一致，调用方业务代码零改动。
3. **一个 jar 双版本自动装配**：同时注册 Boot 2 与 Boot 3 的自动配置入口，消除调用方手写 `@Import` 的补丁。

## 2. 包结构与职责

```
top.yms.storage
├── constants/StorageConstants.java      # 请求头名、返回码、写策略常量、请求作用域属性名
├── em/
│   ├── MsgCd.java                       # SUCCESS(000000) / FAILED(999999)
│   ├── ErrorCode.java                   # 错误码接口
│   ├── StorageClientErrorCode.java      # 205001~205005 客户端异常码
│   └── StorageClientException.java      # 运行时异常，携带 ErrorCode
├── entity/
│   ├── BaseResponse<T>                  # {code, message, data} + success/failed 工厂
│   ├── UploadResp                       # {fileId, downloadUrl, viewUrl}
│   ├── DeleteResp                       # {fileId}
│   └── FileMetaVo                       # 元数据 VO（createTime 用 yyyy-MM-dd'T'HH:mm:ss）
└── client/
    ├── StorageClient.java               # 对外接口（5 个方法）
    ├── config/
    │   ├── StorageClientProperties      # @ConfigurationProperties("storage.client")
    │   └── StorageClientAutoConfiguration
    └── impl/
        ├── FileClient                   # HttpURLConnection 底层 HTTP 封装
        └── StorageClientImpl            # 业务封装、异常转换、code 判定
```

> 说明：`BaseResponse`、DTO、枚举、常量同时被后端 `mingyang-file-storage` 通过 Maven 依赖复用，保证服务端与客户端的报文契约来自同一份代码，从源头消除字段漂移。

## 3. 关键设计决策

### 3.1 为什么用 `HttpURLConnection` 而非 RestTemplate / HttpClient
- Java 8 无 `java.net.http.HttpClient`（Java 11 才有）；
- `RestTemplate` 属于 `spring-web`，引入会强绑定 Spring 版本并增加传递依赖；
- `HttpURLConnection` 在 JDK 8~21 行为稳定、零额外依赖，multipart 与流式读写完全可控，适合 SDK 这种需要「最小依赖、最大兼容」的库。

### 3.2 双版本自动装配
| 文件 | 作用 | 适用版本 |
|---|---|---|
| `META-INF/spring.factories` | `EnableAutoConfiguration` → `StorageClientAutoConfiguration` | Spring Boot 2.x |
| `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` | 自动配置类全限定名 | Spring Boot 3.x |

Boot 3 忽略 `spring.factories` 的 `EnableAutoConfiguration` 项、只读 `AutoConfiguration.imports`；Boot 2 只读 `spring.factories`。两者并存，一个 jar 即可覆盖两代：
- `task-view-server`（Boot 2.3.6）：自动装配生效，无需改动；
- `mingyang-note-server`（Boot 3.5.16）：自动装配生效，原 `StorageSdkConfiguration` 中的 `@Import` 补丁可移除。

`spring-boot` / `spring-boot-autoconfigure` 声明为 `provided`，`@ConfigurationProperties`、`@ConditionalOnMissingBean` 等注解仅在编译期需要，运行期由宿主 Boot 提供。

### 3.3 超时与 UTF-8
- 新增 `connectTimeoutMs`(默认 10000) / `readTimeoutMs`(默认 300000) 两个可选配置，兼容大文件上传下载的耗时；
- 响应统一按 `StandardCharsets.UTF_8` 解码，避免中文文件名/响应乱码；
- `ObjectMapper` 注册 `JavaTimeModule` 并关闭时间戳序列化，匹配 `FileMetaVo.createTime` 的 `yyyy-MM-dd'T'HH:mm:ss` 格式。

### 3.4 multipart 边界与文件名安全
- 每次上传生成 UUID 作为 boundary；
- 用 `Files.probeContentType` 推断 Content-Type，缺省 `application/octet-stream`；
- 对文件名过滤 `\r`、`\n`、`"`，防止污染 multipart 头；
- 8KB 缓冲区流式写出，避免大文件整包入堆。

## 4. 请求与响应契约

**公共请求头**（`FileClient.setCommonHeaders`）：
- `token`：来自 `storage.client.token`
- `sysId`：来自 `storage.client.sysId`
- `reqId`：每次请求生成 32 位无横线 UUID
- `Accept: application/json`

| 方法 | HTTP | 路径 | 备注 |
|---|---|---|---|
| `getFileMetaInfo` | GET | `/file/storage/get-meta-info/{id}` | 解析 `BaseResponse<FileMetaVo>` |
| `delete` | DELETE | `/file/storage/delete/{id}` | 解析 `BaseResponse<DeleteResp>` |
| `upload` | POST | `/file/storage/upload` | multipart 字段名 `file` |
| `download` | GET | `/file/storage/download/{id}` | 下载到 `File`；免鉴权 |
| `preview` / `getInputStream` | GET | `/file/storage/preview/{id}` | 取文件流；免鉴权 |

**异常处理**（`StorageClientImpl`）：
- IO 异常统一包装为 `StorageClientException`，附对应错误码：上传 `205001`、取流 `205002`、取元数据 `205003`、删除 `205005`；
- `getFileMetaInfo` 遇到后端 `999999` 时返回 `null`（与旧版一致）；
- `destroy` 遇到后端 `999999` 时抛 `205005`。

## 5. 兼容性验证记录
- `javap -verbose`：class major version = 52（Java 8）；
- 使用 JDK 8 `javac` 编译测试程序并运行，通过本 SDK 成功调用新后端完成 upload → getFileMetaInfo → getFileStream → destroy 全链路；
- 已安装到本地仓库 `~/.m2/repository/top/yms/storage/mingyang-file-storage-client/1.0.0/`。

---

## 6. v2 能力扩展

在保持 Java 8 字节码（major 52）与旧 5 个方法签名不变的前提下，以 `default` 方法扩展 6 项能力，未升级的第三方实现不受影响：

- **分片上传**：`FileClient` 新增 `initChunk`（JSON POST）、`chunkStatus`、`uploadChunk`（multipart + query 参数）、`completeChunk`、`abortChunk`；`StorageClientImpl` 做异常到 `StorageClientErrorCode`（205006~205008）的转换；
- **一键大文件** `StorageClient.uploadLarge(File, chunkSize)`：计算 MD5 → init（秒传直接返回）→ 按 `chunkStatus` 跳过已传分片 → `LimitedInputStream` 流式发送单片（不整片入内存、不重复读文件、close 不关闭底层流）→ complete；
- **Range 下载** `getFileStreamRange`：设置 `Range: bytes=start-end`，接受 206/200；
- **缩略图 / 文本预览**：`getThumbnail`、`getPreviewText`，对应 `PreviewTextResp`；
- 新增 DTO：`ChunkInitResp`、`PreviewTextResp`；URL 参数与 JSON 字符串均做 UTF-8 编码与转义，响应按 UTF-8 解码。

### 验证记录
Java 8 `javac` 编译 + 运行端到端通过：`uploadLarge` → 秒传 `instant=true` 且 fileId 一致 → `getPreviewText` → `getFileStreamRange` → `destroy`，class major version 仍为 52。
