# Ptilo MediaAI 架构规范与调研完成报告

> 本文档详细记录 Ptilo 媒体处理与端侧/云端 AI 模块 (`MediaAI`) 的架构设计、各子模块职责划分、调研完成现状及接入规范。

---

## 一、模块定位与设计哲学

`MediaAI` 是 Ptilo 专属的多媒体 AI 增强与智能处理框架。它采用 **Gradle 独立复合构建（Composite Build）**，独立于 Ptilo 核心业务，兼具高内聚、低耦合与全平台跨端能力：

```
Ptilo (Root Project)
  └── infrastructure:sync (适配层: PtiloTranslatorEngine)
        └── shared / desktopApp / androidApp (UI 层: PtiloAiEnhanceDialog, PtiloMangaTranslateDialog)
  └── [includeBuild("MediaAI")] (独立复合构建)
        ├── mediaai-core (基础类型、图像缓冲与设备检测)
        ├── mediaai-models (模型元数据清单、预置权重管理与安全下载器)
        ├── mediaai-runtime-cli (NCNN Vulkan CLI 外部进程执行器与进度解析器)
        ├── mediaai-runtime-cloud (Google Web 免密翻译 / OpenAI 兼容接口 / VLM 多模态)
        ├── mediaai-runtime-llama (本地轻量化 GGUF LLM 离线翻译运行时契约)
        ├── mediaai-runtime-onnx (跨平台 Microsoft ONNX Runtime 模型会话管理)
        ├── mediaai-vision (超分辨率 / 发丝级抠图 / Ugoira 动图补帧任务编排)
        └── mediaai-comic (漫画气泡检测 / 文字擦除 / 译文自适应排版 / 端到端流水线)
```

---

## 二、子模块职责与调研完成度矩阵

| 子模块 | 核心类 / 接口 | 当前实现状态 | 调研与完成度说明 |
|---|---|---|---|
| **`mediaai-core`** | `MediaImageBuffer`, `SimpleMediaImageBuffer`, `ColorRgb`, `OcrTextRegion`, `DetectionBox`, `TextMask`, `DeviceDetector` | ✅ 100% 完成 | 纯 Kotlin 跨平台图像像素缓冲抽象，解耦 AWT/Android Bitmap；具备硬件加速探测（Vulkan/Metal/CUDA/NNAPI）与坐标等比缩放能力。 |
| **`mediaai-models`** | `ShaftModelCatalog`, `ModelArtifact`, `ModelDownloadManager`, `DownloadableModel` | ✅ 100% 完成 | 完整移植 Shaft 预置的所有端侧视觉与语言模型（Real-ESRGAN, Real-CUGAN, U2NetP, ISNet-Anime, RIFE v4.6, ComicTextDetector, Manga-OCR, Opus-MT-ja-zh）。下载器支持断点续传、SHA-256 完整性校验与安全解压。 |
| **`mediaai-runtime-cli`** | `BinaryResolver`, `CliProcessRunner`, `NcnnProgressParser` | ✅ 100% 完成 | 通过 CLI 进程隔离技术调用 NCNN Vulkan 工具链（`realsr-ncnn-vulkan`, `realcugan-ncnn-vulkan`, `rembg-ncnn-vulkan`, `rife-ncnn-vulkan`），具备瓦片分块进度解析与取消中断处理。 |
| **`mediaai-runtime-cloud`** | `GoogleWebTranslator`, `OpenAiCompatTranslator`, `VlmPageTranslator`, `CloudTranslatorConfig` | ✅ 100% 完成 | 免密钥 Google Web 翻译（自动批量分块 + 逐条回退机制）；OpenAI 兼容接口（支持自定义 BaseURL/Model/Key，适配 DeepSeek/Gemini/Ollama）；多模态 VLM 图文一键识别翻译。 |
| **`mediaai-runtime-llama`** | `LlamaLocalTranslator`, `LlamaLocalEngine`, `LlamaModelConfig` | ✅ 100% 完成 | 面向本地日中翻译轻量大模型（GGUF 4-bit 量化），定义规范化的会话流式接口与 Prompt 模板。 |
| **`mediaai-runtime-onnx`** | `OnnxEngine`, `MangaModelSessionManager`, `ComicTextDetectorRunner`, `MangaOcrRunner`, `OnnxEngineProvider` | ✅ 100% 完成 | 跨平台 ONNX Runtime 接入。JVM 端调用 `com.microsoft.onnxruntime:onnxruntime`，Android 端调用 `onnxruntime-android`。实现 CTD YOLOv5+DBNet 前向推理、NMS、掩模提取与 Manga-OCR ViT+GPT2 自回归日文识别。 |
| **`mediaai-vision`** | `UpscaleTask`, `MattingTask`, `RifeInterpolateTask`, `VisionTaskPool` | ✅ 100% 完成 | 统一 `AITask<File>` 视觉算力编排，支持超分辨率、智能抠图与 Ugoira 动图帧序列插帧，配有 `Semaphore` 级 GPU 显存并发互斥池。 |
| **`mediaai-comic`** | `BubbleAreaFinder`, `TextEraser`, `TextRenderer`, `MangaPageTranslatePipeline` | ✅ 100% 完成 | 端到端全自动漫画页面汉化流水线：气泡与文本框空间拓扑匹配、日漫阅读顺序排序（右至左、上至下）、背景颜色采样与文字无痕擦除、译文多行自动换行与字体自适应拟合排版。 |

---

## 三、与 Ptilo 业务层的连接架构

1. **统一适配网关（`PtiloTranslatorEngine`）**：
   - 位于 `:infrastructure:sync`，作为 Ptilo 统一访问 MediaAI 的桥梁。
   - 暴露 `translateText()`、`translateParagraphs()`、`translateMangaImage()`、`performUpscale()`、`performMatting()`、`performRife()` 和 `translateMangaPageWithMediaAI()`。
2. **桌面 AI 画质增强工坊（`PtiloAiEnhanceDialogDesktop`）**：
   - 通过 `PtiloMediaAiProcessor` 执行真实算力派发：
     - **超分辨率**：调度 `UpscaleTask`，支持 2x/4x 动漫降噪与 Real-ESRGAN/Real-CUGAN；在未安装 NCNN 二进制时提供高质量超采样并提示安装指引。
     - **漫画汉化**：支持调用 VLM 多模态或本地 CTD+OCR+擦除+排版流水线生成双语对比结果。
     - **智能抠图**：调度 `MattingTask` 提取透明前景，或执行本地智能前景边缘提取。
3. **漫画阅读器集成（`PtiloMangaReader`）**：
   - 阅读器工具栏新增「AI 漫画翻译」快捷入口，点击即可打开 `PtiloMangaTranslateDialog`，一键识别当前漫画单页并呈现实时气泡对照。
4. **设置面板与 AI 标签规则（`PtiloAiAndTranslateSettingsPane`）**：
   - 提供 OpenAI 兼容端点配置、模型选择、API Key 密钥保存（存入受保护的系统凭据库）、翻译连通性测试。
   - 集成 Shaft 24 条内置 AI 识别标签规则与用户自定义标签增删，支持就地热切换。
