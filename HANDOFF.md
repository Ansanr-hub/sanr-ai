# sanr-ai 项目交接说明（给 dsh）

## 一句话状态

当前是 Minecraft 26.2 Fabric 服务端问答 mod，版本 `2.9.0`。已把内置 Qwen 从 ONNX fp32 改为 **llama.cpp GGUF Q5_K_M**，单 jar 发布，保持所有普通问答都调用 Qwen；质量优先，不用 Q4，不改提示词，不跳过高把握问题。

## 关键路径

- 项目根目录：`F:\WB_Workspace\2026-11-21-22-34-20\sanr-ai`
- 发布目录：`F:\WB_Workspace\sanr-ai-mod-package`
- 最终发布包：`F:\WB_Workspace\sanr-ai-mod-package\sanr-ai-2.9.0.jar`
- 模型源文件：`F:\WB_Workspace\qwen-work\modelscope\models\Qwen--Qwen2.5-0.5B-Instruct-GGUF\snapshots\master\qwen2.5-0.5b-instruct-q5_k_m.gguf`
- 历史记录：`C:\Users\Administrator\WorkBuddy\2026-11-21-22-34-20\.workbuddy\memory\2026-12-09.md`
- 本地 `mods` 目录**不要放**这个 mod；用户要求只放 F 盘发布目录，自己上传服务器。

## 当前代码状态

- `src/main/java/com/ansanr/ai/QwenLlm.java`
  - 已完全重写为 llama.cpp GGUF 推理
  - 用 `de.kherud:llama:3.3.0`（JNI，Windows/Linux CPU 原生库内置在 jar）
  - 模型资源名：`qwen-q5.gguf`
  - 量化：`Qwen2.5-0.5B-Instruct-Q5_K_M`
  - context：`1024`
  - threads：`max(1, min(8, availableProcessors - 1))`，8 核机器为 7 线程
  - 采样：greedy，`temperature=0`，`nPredict=64`，stop string `<|im_end|>`
  - 不用 flash attention，不用 cachePrompt（实测更慢）
  - 仍有 256 条 LRU 问答缓存，重复问题 0ms
  - 空闲 180 秒自动 close 模型释放内存，可 JVM 参数 `-Dsanr.qwen.idleUnloadMs=毫秒` 调整，`0` 禁用
  - 数学题在入口直接返回 null，不调用 Qwen
- `src/main/java/com/ansanr/ai/AnswerEngine.java`
  - `LlmStore.enabled()` 且非数学/闲聊/未匹配时，所有普通问答都调用 Qwen
  - 不要改回“高把握跳过 Qwen”
- `SanrAi.java`
  - 2 个低优先级守护后台线程
  - `llm开` 时后台预热 Qwen
  - 服务器 `SERVER_STARTED` 后如果 LLM 已开也预热
  - 聊天事件只在后台线程推理，`server.execute()` 回主线程广播

## 构建

```bash
cd /f/WB_Workspace/2026-11-21-22-34-20/sanr-ai
python build_local.py
```

构建输出：

`build/libs/sanr-ai-2.9.0.jar`

当前大小约 `570,587,920` 字节（545MB），小于服务器 2GB 单文件上限。

构建脚本现在是**单 jar**，不再生成 `sanr-ai-qwen-data-*.jar`。

## 验证命令

```bash
cd /f/WB_Workspace/2026-11-21-22-34-20/sanr-ai

# Qwen 输出与耗时
java -Dfile.encoding=UTF-8 @build/test/cp_single.args QwenTest

# 预热 + 问答拆分耗时
java -Dfile.encoding=UTF-8 @build/test/cp_single.args WarmPerfTest

# 自检：数学绕行、质量、缓存
java -Dfile.encoding=UTF-8 @build/test/cp_single.args SelfCheck all

# 空闲卸载（短阈值）
java -Dsanr.qwen.idleUnloadMs=1000 -Dfile.encoding=UTF-8 @build/test/cp.args SelfCheck unload
```

注意：`build/test/cp_single.args` 是当前单 jar 测试类路径；如果改了依赖，重新生成它，确保包含：

- `build/test`
- `build/libs/sanr-ai-2.9.0.jar`
- `.deps/*.jar`
- Minecraft libraries

## 当前实测数据

- Q5 GGUF 原生测试：加载约 4～7 秒，单次生成约 2.6～6 秒
- 原 ONNX fp32：约 21.5 秒
- 内存：GGUF 约 500MB，原 ONNX 约 2.4GB
- 缓存命中：0ms（LRU 从 256 提到 1024，重复问题仍 0ms）
- 输出质量：刷铁塔问题包含完整“村民交易/矿石熔炼”，与 fp32 一致
- 2026-12-12 代码优化后实测：预热 6383ms，首答 3711ms，缓存命中 0ms，质量 PASS（结论/铁傀儡/村民交易齐全），缓存一致性 PASS

## 已试过但不要重复的坑

- **不要回退 ONNX fp32**：太慢、太大、2.4GB 需要拆包
- **不要 Q4_K_M**：更快但质量下降，答案少了“村民交易/矿石熔炼”
- **不要短提示词/资料截断**：曾缺“结论”且更慢
- **不要 flash attention + cachePrompt**：旧 JNI 上反而明显变慢
- **不要高把握跳过 Qwen**：用户明确要求所有普通问答都调用 Qwen
- **不要并行多个 Qwen 推理**：QwenLlm 是 synchronized，模型单例，避免争抢

## 用户偏好 / 硬约束

- 要速度，但**质量和功能不能掉**
- 明确选择：**Q5，不要 Q4**
- 所有普通问答都走 Qwen
- 服务器单文件上传上限 2GB
- 本地 `mods` 不放，交付包只在 `F:\WB_Workspace\sanr-ai-mod-package`
- 不喜欢反复确认，能直接做就直接做；破坏性操作除外

## 备份

旧版本备份在：

`F:\WB_Workspace\2026-11-21-22-34-20\sanr-ai\build\old-jars\`

包括 ONNX 双 mod 版本、ctx2048 版本等。

## 如果继续优化

优先级建议：

1. 只做不改模型/提示词/采样/质量的代码优化
2. 线程数已在 8 核上压测，7 线程最优，不要再盲目加线程
3. ctx1024 已验证输出一致且更快，不要回 2048
4. 真要更大提升，只能换硬件/GPU 或接受精度变化，先问用户
