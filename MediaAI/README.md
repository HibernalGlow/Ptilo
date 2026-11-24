# MediaAI: Cross-Platform Media Processing & Intelligence Suite

MediaAI is a standalone multiplatform suite providing on-device and cloud-assisted AI features for Ptilo and companion tools.

## Architecture

- **`mediaai-core`**: Core image buffers (`MediaImageBuffer`), geometry/regions (`ComicRegion`), tasks and hardware accelerator detectors.
- **`mediaai-models`**: Neural network metadata catalog (`ShaftModelCatalog`), model definitions and verified download manager (`ModelDownloadManager`).
- **`mediaai-runtime-cli`**: Subprocess executor for NCNN Vulkan native binaries (Real-ESRGAN, Real-CUGAN, Rembg, RIFE) with tile progress parsing.
- **`mediaai-runtime-cloud`**: Zero-config Google Web translation, OpenAI-compatible API translation and Multimodal VLM comic translation.
- **`mediaai-runtime-llama`**: Local quantized GGUF LLM translation engine contracts.
- **`mediaai-runtime-onnx`**: Microsoft ONNX Runtime wrapper for CTD (Comic Text Detector) and Manga-OCR (ViT + GPT-2) with session pooling.
- **`mediaai-vision`**: High-level visual tasks for super-resolution, background matting and Ugoira frame interpolation.
- **`mediaai-comic`**: End-to-end comic translation pipeline: bubble detection, OCR, text erasing, and auto-typesetting text rendering.

## Integration

In Ptilo, `infrastructure:sync` depends on MediaAI modules via composite build (`includeBuild("MediaAI")`), and provides `PtiloTranslatorEngine` and `PtiloMediaAiProcessor` to Compose UI components.
