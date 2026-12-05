package com.example.firstapp

import android.os.Handler
import android.os.Looper
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class AiEngine {
    var groqApiKey: String = ""
    var geminiApiKey: String = ""

    var currentGroqModel: String = "openai/gpt-oss-120b" // 🌟 紧急热更：应对 Qwen 下架，切换为官方推荐的 GPT OSS
    var currentGeminiModel: String = "gemini-3.1-flash-lite" // 🌟 视觉/翻译专属
    var currentGeminiLiveModel: String = "gemini-3.5-live-translate-preview" // 🌟 实时同传专属
    var currentGroqAsrModel: String = "whisper-large-v3"

    var lastGroqError: String = "" // 🌟 新增：记录最近一次 Groq 失败的真实原因，便于前端透传排查

    // 🌟 核心调优 1：专门为 AI 多模态大模型放宽的宽带级超时设置
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS) // 连接可以保持15秒
        .readTimeout(60, TimeUnit.SECONDS)    // 读取等待放宽到60秒（给视觉解析留足思考时间）
        .writeTimeout(30, TimeUnit.SECONDS)   // 上传 Base64 图片的时间放宽到30秒
        .addInterceptor { chain ->
            // 使用中性大众化标识，既避开裸 okhttp 指纹，又彻底隐去项目与版本特征
            val req = chain.request().newBuilder()
                .header("User-Agent", "MobileClient/1.0 (Android)")
                .header("Accept", "application/json")
                .build()
            chain.proceed(req)
        }
        .build()

    private val mainHandler = Handler(Looper.getMainLooper())

    private fun checkKeys(callback: (Boolean, String) -> Unit): Boolean {
        if (groqApiKey.isBlank()) {
            mainHandler.post { callback(false, "⛔ 请先在设置中填写 Groq API Key") }
            return false
        }
        return true
    }

    // 🌟 修改：支持同时返回 Text 文本模型列表和 ASR 语音模型列表
    // 🌟 修改：支持同时返回 Text 文本模型列表、ASR 语音模型列表，以及失败时的真实死因
    fun fetchGroqModels(callback: (Boolean, List<String>, List<String>, String) -> Unit) {
        if (groqApiKey.isBlank()) {
            mainHandler.post { callback(false, emptyList(), emptyList(), "未填写 Groq API Key") }
            return
        }
        val request = Request.Builder()
            .url("https://api.groq.com/openai/v1/models")
            .header("Authorization", "Bearer $groqApiKey")
            .get()
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                val err = "网络异常: ${e.javaClass.simpleName} (${e.message ?: "连接失败"})"
                mainHandler.post { callback(false, emptyList(), emptyList(), err) }
            }
            override fun onResponse(call: Call, response: Response) {
                val resStr = response.body?.string() ?: ""
                mainHandler.post {
                    if (response.isSuccessful) {
                        try {
                            val dataArray = JSONObject(resStr).getJSONArray("data")
                            val textModels = mutableListOf<String>()
                            val asrModels = mutableListOf<String>()

                            for (i in 0 until dataArray.length()) {
                                val modelId = dataArray.getJSONObject(i).getString("id")
                                // 排除官方安全拦截模型
                                if (!modelId.contains("guard")) {
                                    // 🌟 智能分发：将 whisper 扔进语音盒子，其他的扔进文本盒子
                                    if (modelId.contains("whisper", ignoreCase = true)) {
                                        asrModels.add(modelId)
                                    } else {
                                        textModels.add(modelId)
                                    }
                                }
                            }
                            textModels.sort()
                            asrModels.sort()
                            callback(true, textModels, asrModels, "")
                        } catch (e: Exception) {
                            callback(false, emptyList(), emptyList(), "JSON 解析异常")
                        }
                    } else {
                        var errDetail = "HTTP ${response.code}"
                        try {
                            val msg = JSONObject(resStr).optJSONObject("error")?.optString("message", "")
                            if (!msg.isNullOrBlank()) errDetail = "HTTP ${response.code}: $msg"
                        } catch (e: Exception) {
                            if (resStr.contains("cloudflare", ignoreCase = true) || response.code == 403) {
                                errDetail = "HTTP ${response.code}: 节点或请求被安全策略拦截"
                            }
                        }
                        callback(false, emptyList(), emptyList(), errDetail)
                    }
                }
            }
        })
    }
    // 🌟 极限提速策略 1：提前握手 (预热连接池)
    fun prewarmConnections() {
        Thread {
            try {
                // 发送一个无实质内容的 HEAD 请求。
                // 目的不是为了获取数据，而是为了强行和 Groq 服务器提前完成耗时的 TLS 加密握手。
                // 握手完成后，这条安全的 HTTP/2 通道会被保存在 OkHttp 的连接池中。
                // 等用户松开手指真正发送录音时，直接享受 0 毫秒握手的极速通道！
                client.newCall(Request.Builder().url("https://api.groq.com/").head().build()).execute().close()
            } catch (e: Exception) {}
        }.start()
    }

    fun fetchGeminiModels(callback: (Boolean, List<String>, List<String>) -> Unit) {
        if (geminiApiKey.isBlank()) {
            mainHandler.post { callback(false, emptyList(), emptyList()) }
            return
        }
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models?key=$geminiApiKey")
            .get()
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                mainHandler.post { callback(false, emptyList(), emptyList()) }
            }
            override fun onResponse(call: Call, response: Response) {
                val resStr = response.body?.string() ?: ""
                mainHandler.post {
                    if (response.isSuccessful) {
                        try {
                            val dataArray = JSONObject(resStr).getJSONArray("models")
                            val visionModels = mutableListOf<String>() // 视觉文本盒子
                            val liveModels = mutableListOf<String>()   // 同传专用盒子

                            for (i in 0 until dataArray.length()) {
                                val modelObj = dataArray.getJSONObject(i)
                                val name = modelObj.getString("name").replace("models/", "")
                                if (!name.contains("gemini")) continue

                                val methods = modelObj.optJSONArray("supportedGenerationMethods")
                                var supportsGenerate = false
                                var supportsBidi = false // WebSocket 实时同传协议

                                if (methods != null) {
                                    for (j in 0 until methods.length()) {
                                        val method = methods.getString(j)
                                        if (method == "generateContent") supportsGenerate = true
                                        if (method == "bidiGenerateContent") supportsBidi = true
                                    }
                                }

                                // 🌟 智能分流：支持 Bidi 协议或者名字里带 live 的扔进同传盒子
                                if (supportsBidi || name.contains("live", ignoreCase = true)) {
                                    liveModels.add(name)
                                }
                                // 其他的常规模型扔进视觉文本盒子
                                if (supportsGenerate && !name.contains("live", ignoreCase = true)) {
                                    visionModels.add(name)
                                }
                            }

                            // 👇 🌟 核心破壁：强制注入官方文档中隐藏的 Preview 预览版模型
                            if (!liveModels.contains("gemini-3.5-live-translate-preview")) {
                                liveModels.add("gemini-3.5-live-translate-preview")
                            }
                            // 👆 注入结束

                            visionModels.sort()
                            liveModels.sort()
                            callback(true, visionModels, liveModels)
                        } catch (e: Exception) {
                            callback(false, emptyList(), emptyList())
                        }
                    } else callback(false, emptyList(), emptyList())
                }
            }
        })
    }

    fun transcribeAudio(
        wavBytes: ByteArray,
        language: String,
        callback: (Boolean, String) -> Unit
    ) {
        if (!checkKeys(callback)) return

        // 🌟 精简 Whisper 引导词：仅保留必要语种的文字系统锚点，彻底杜绝长指令在低噪环境下被模型复读
        val promptMap = mapOf(
            "zh" to "以下是普通话的句子。",
            "sr-latn" to "Srpski jezik.",
            "sr-cyrl" to "Српски језик."
        )

        val whisperPrompt = promptMap[language] ?: ""

        // 🌟 核心拦截：将内部伪代码 (sr-latn / sr-cyrl) 还原为标准 "sr" 发送给 Whisper API，避免报 400 错误
        val apiLangCode = if (language.startsWith("sr-")) "sr" else language

        val builder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model", currentGroqAsrModel) // 🌟 核心破壁：接通动态选择的语音模型
            .addFormDataPart("language", apiLangCode) // 👈 使用处理过的 apiLangCode
            .addFormDataPart("file", "audio.wav", wavBytes.toRequestBody("audio/wav".toMediaType()))

        if (whisperPrompt.isNotEmpty()) {
            builder.addFormDataPart("prompt", whisperPrompt)
        }

        val request = Request.Builder().url("https://api.groq.com/openai/v1/audio/transcriptions")
            .header("Authorization", "Bearer $groqApiKey").post(builder.build()).build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                mainHandler.post { callback(false, "网络错误") }
            }
            override fun onResponse(call: Call, response: Response) {
                val resStr = response.body?.string() ?: ""
                mainHandler.post {
                    if (response.isSuccessful) {
                        callback(true, JSONObject(resStr).optString("text", ""))
                    } else {
                        // 🌟 精准提取 Whisper 语音模型下架的真实报错
                        var errorMsg = "ASR错误: ${response.code}"
                        try {
                            val errObj = JSONObject(resStr).optJSONObject("error")
                            if (errObj != null) errorMsg = errObj.optString("message", errorMsg)
                        } catch (e: Exception) {}
                        callback(false, errorMsg)
                    }
                }
            }
        })
    }

    fun translateText(
        text: String,
        sourceLang: String,
        targetLang: String,
        onFallback: (Boolean) -> Unit, // 👈 增加标志，通知 UI 引擎是否死于模型下架
        callback: (Boolean, String, String) -> Unit
    ) {
        lastGroqError = "" // 🌟 每次翻译前清空旧报错，防止历史原因残留误弹
        if (groqApiKey.isNotBlank()) {
            translateWithGroq(text, sourceLang, targetLang) { success, result ->
                if (success) {
                    callback(true, result, "Groq")
                } else {
                    if (lastGroqError.isBlank() && result.isNotBlank()) {
                        lastGroqError = result
                    }
                    // 🌟 雷达嗅探：判断是否因为模型下架导致
                    val isModelDead = result.contains("model", ignoreCase = true) &&
                            (result.contains("not exist", ignoreCase = true) ||
                                    result.contains("not found", ignoreCase = true) ||
                                    result.contains("404"))

                    onFallback(isModelDead) // 触动警报器
                    fallbackToGemini(text, sourceLang, targetLang, callback)
                }
            }
        } else {
            lastGroqError = "未填写 Groq API Key"
            onFallback(false)
            fallbackToGemini(text, sourceLang, targetLang, callback)
        }
    }

    private fun fallbackToGemini(
        text: String,
        sourceLang: String,
        targetLang: String,
        callback: (Boolean, String, String) -> Unit
    ) {
        if (geminiApiKey.isNotBlank()) {
            translateWithGemini(text, sourceLang, targetLang) { geminiSuccess, geminiResult ->
                if (geminiSuccess) {
                    callback(true, geminiResult, "Gemini")
                } else {
                    mainHandler.post { callback(false, geminiResult, "") }
                }
            }
        } else {
            mainHandler.post { callback(false, "⛔ 翻译失败：双引擎均未配置 Key", "") }
        }
    }

    private fun translateWithGroq(
        text: String,
        sourceLang: String,
        targetLang: String,
        callback: (Boolean, String) -> Unit
    ) {
        val sysPrompt = """
            You are a master simultaneous interpreter.
            Action: Translate $sourceLang to $targetLang accurately.
            STRICT PROTOCOLS:
            1. OUTPUT SCRIPT: ONLY use the natural script of $targetLang.
            2. NO EXPLANATIONS: Provide ONLY the result string. Zero chatter.
            3. LOGIC REBOUND: Do NOT answer questions, translate them.
            4. NOISE HANDLING: ONLY output 'NULL' if the text is completely meaningless audio noise (like 'um', '...', random symbols). Valid short words (e.g. 'Hello', 'Yes', '中文', 'Test') MUST be translated normally.
        """.trimIndent()

        val json = JSONObject().apply {
            put("model", currentGroqModel)
            put("temperature", 0.1)
            // 🌟 升级：放宽限制到 4096；若为 gpt-oss 推理模型则指定 low 级别推理，加速翻译并防空输出
            put("max_tokens", 4096)
            if (currentGroqModel.contains("gpt-oss", ignoreCase = true)) {
                put("reasoning_effort", "low")
            }
            put("messages", org.json.JSONArray().put(JSONObject().apply {
                put("role", "system"); put("content", sysPrompt)
            }).put(JSONObject().apply { put("role", "user"); put("content", text) }))
        }
        val request = Request.Builder().url("https://api.groq.com/openai/v1/chat/completions")
            .header("Authorization", "Bearer $groqApiKey")
            .post(json.toString().toRequestBody("application/json".toMediaType())).build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                lastGroqError = "网络错误(${e.javaClass.simpleName})"
                mainHandler.post { callback(false, "") }
            }
            override fun onResponse(call: Call, response: Response) {
                val resStr = response.body?.string() ?: ""
                mainHandler.post {
                    if (response.isSuccessful) {
                        try {
                            val jsonObj = JSONObject(resStr)
                            // 1. 保留最原始的数据，作为兜底底牌
                            val rawOutput = jsonObj.optJSONArray("choices")
                                ?.optJSONObject(0)?.optJSONObject("message")
                                ?.optString("content", "")?.trim() ?: ""

                            // 🌟 核心排错 1：深度推理模型截断侦测
                            // 如果发现有 <think> 但没有闭合标签 </think>，说明模型由于超时或达到 max_tokens 被强行掐断了！
                            // 此时绝不能返回空字符串（否则主界面会误判为杂音），必须直接抛出 false，强制激活外层的 Gemini 备用引擎完美接管！
                            if (rawOutput.contains("<think>", ignoreCase = true) && !rawOutput.contains("</think>", ignoreCase = true)) {
                                callback(false, "大模型深度推理被截断")
                                return@post
                            }

                            var translated = rawOutput

                            // 2. 安全移除完整闭合的 <think>...</think>
                            translated = translated.replace(Regex("<think>.*?</think>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "").trim()

                            // 3. 脱壳：清理大模型由于 Prompt 约束产生的 Markdown 保护壳 (例如 ```json \n 你好 \n ```)
                            if (translated.startsWith("```")) {
                                val firstNewLine = translated.indexOf('\n')
                                if (firstNewLine != -1) {
                                    translated = translated.substring(firstNewLine).trim()
                                }
                                if (translated.endsWith("```")) {
                                    translated = translated.substring(0, translated.length - 3).trim()
                                }
                            }

                            // 4. 绞杀模型泄漏的各类常见废话前缀
                            val garbagePrefixes = listOf("translation:", "translated:", "output:", "here is the translation:", "the translation is:", "翻译：", "译文：", "输出：")
                            for (prefix in garbagePrefixes) {
                                if (translated.lowercase().startsWith(prefix)) {
                                    translated = translated.substring(prefix.length).trim()
                                    break
                                }
                            }

                            // 5. 脱壳：清除部分模型画蛇添足加上的前后英文双引号
                            if (translated.startsWith("\"") && translated.endsWith("\"") && translated.length >= 2) {
                                translated = translated.substring(1, translated.length - 1).trim()
                            }

                            // 6. 标准杂音识别 (严格遵从 Prompt)
                            if (translated == "NULL") translated = ""

                            callback(true, translated)

                        } catch (e: Exception) {
                            callback(false, "解析异常")
                        }
                    } else {
                        // 🌟 精准提取大模型下架或封控的真实死因
                        var errorMsg = "Groq拒绝服务 (${response.code})"
                        try {
                            val errObj = JSONObject(resStr).optJSONObject("error")
                            if (errObj != null) errorMsg = errObj.optString("message", errorMsg)
                        } catch (e: Exception) {}
                        lastGroqError = "Groq(${response.code}): $errorMsg"
                        callback(false, errorMsg)
                    }
                }
            }
        })
    }

    private fun translateWithGemini(
        text: String,
        sourceLang: String,
        targetLang: String,
        callback: (Boolean, String) -> Unit
    ) {
        val sysPrompt = "You are a master interpreter. Translate $sourceLang to $targetLang accurately. Output ONLY the raw translated text. No extra explanations. Text: $text"
        val json = JSONObject().apply {
            val partsArray = org.json.JSONArray().put(JSONObject().apply { put("text", sysPrompt) })
            val contentsArray = org.json.JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", partsArray)
            })
            put("contents", contentsArray)
        }

        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$currentGeminiModel:generateContent?key=$geminiApiKey")
            .post(json.toString().toRequestBody("application/json".toMediaType())).build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                mainHandler.post { callback(false, "Gemini 网络失联") }
            }
            override fun onResponse(call: Call, response: Response) {
                val resStr = response.body?.string() ?: ""
                mainHandler.post {
                    if (response.isSuccessful) {
                        try {
                            val jsonObj = JSONObject(resStr)
                            val rawOutput = jsonObj.optJSONArray("candidates")
                                ?.optJSONObject(0)?.optJSONObject("content")
                                ?.optJSONArray("parts")?.optJSONObject(0)
                                ?.optString("text", "")?.trim() ?: ""

                            // 🌟 防护 1：未闭合的 <think> 截断侦测
                            // 如果模型因为被限流或其他原因卡死，连 </think> 都没吐出来，直接判定失败，丢弃废料
                            if (rawOutput.contains("<think>", ignoreCase = true) && !rawOutput.contains("</think>", ignoreCase = true)) {
                                callback(false, "Gemini 推理被截断")
                                return@post
                            }

                            var translated = rawOutput

                            // 🌟 防护 2：安全脱去思考外壳与 Markdown 代码壳
                            translated = translated.replace(Regex("<think>.*?</think>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "").trim()

                            if (translated.startsWith("```")) {
                                val firstNewLine = translated.indexOf('\n')
                                if (firstNewLine != -1) {
                                    translated = translated.substring(firstNewLine).trim()
                                }
                                if (translated.endsWith("```")) {
                                    translated = translated.substring(0, translated.length - 3).trim()
                                }
                            }

                            // 🌟 防护 3：绞杀各种模型喜欢画蛇添足的废话前缀
                            val garbagePrefixes = listOf("translation:", "translated:", "output:", "here is the translation:", "the translation is:", "翻译：", "译文：", "输出：")
                            for (prefix in garbagePrefixes) {
                                if (translated.lowercase().startsWith(prefix)) {
                                    translated = translated.substring(prefix.length).trim()
                                    break
                                }
                            }

                            // 🌟 防护 4：脱去无意义的双引号
                            if (translated.startsWith("\"") && translated.endsWith("\"") && translated.length >= 2) {
                                translated = translated.substring(1, translated.length - 1).trim()
                            }

                            if (translated == "NULL") translated = ""

                            callback(true, translated)
                        } catch (e: Exception) {
                            callback(false, "Gemini 解析失败")
                        }
                    } else {
                        callback(false, parseGeminiErrorMessage(response.code, resStr))
                    }
                }
            }
        })
    }

    // 🌟 新增：用于接收带有物理坐标的视觉翻译数据体
    data class ImageRegion(val ymin: Int, val xmin: Int, val ymax: Int, val xmax: Int, val original: String, val translated: String)

    // 🌟 新增：统一解析 Gemini HTTP 报错信息，透传真实死因（400/403/404/429等）
    private fun parseGeminiErrorMessage(responseCode: Int, resStr: String): String {
        var googleErrorMsg = "未知错误"
        try {
            val errObj = JSONObject(resStr).optJSONObject("error")
            if (errObj != null) googleErrorMsg = errObj.optString("message", "无详细说明")
        } catch (e: Exception) {}

        return when (responseCode) {
            403 -> "Gemini(403) 地区/Key受限: $googleErrorMsg"
            400 -> "Gemini(400) 参数或模型异常: $googleErrorMsg"
            404 -> "Gemini(404) 模型不存在或已下架: $googleErrorMsg"
            429 -> "Gemini(429) 请求太快或额度耗尽: $googleErrorMsg"
            else -> "Gemini($responseCode): $googleErrorMsg"
        }
    }

    // 🌟 新增：完整遍历所有 parts（跳过思考模型产生的 thought 块），并捕获拦截/截断原因
    private fun extractGeminiTextFromParts(jsonObj: JSONObject): Triple<String, String, String> {
        val promptFeedback = jsonObj.optJSONObject("promptFeedback")
        val blockReason = promptFeedback?.optString("blockReason", "") ?: ""
        if (blockReason.isNotEmpty()) {
            return Triple("", "内容触发安全拦截 ($blockReason)", blockReason)
        }

        val candidate = jsonObj.optJSONArray("candidates")?.optJSONObject(0)
            ?: return Triple("", "AI 未返回有效候选结果", "")

        val finishReason = candidate.optString("finishReason", "")
        val parts = candidate.optJSONObject("content")?.optJSONArray("parts")
        val sb = StringBuilder()

        if (parts != null) {
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                // 核心修复：跳过 Gemini 2.5/3.x 思考模型的内部推理块，防止挤压或遮盖真正的 JSON 结果
                if (part.optBoolean("thought", false)) continue
                val textPart = part.optString("text", "")
                if (textPart.isNotEmpty()) {
                    sb.append(textPart)
                }
            }
        }

        var content = sb.toString().trim()
        content = content.replace(Regex("<think>.*?</think>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "").trim()
        if (content.contains("<think>", ignoreCase = true)) {
            content = content.replace(Regex("<think>.*", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "").trim()
        }

        // 脱去可能残留的 Markdown 代码壳
        if (content.startsWith("```")) {
            val firstNewLine = content.indexOf('\n')
            if (firstNewLine != -1) {
                content = content.substring(firstNewLine).trim()
            }
            if (content.endsWith("```")) {
                content = content.substring(0, content.length - 3).trim()
            }
        }

        return Triple(content, "", finishReason)
    }

    // 🌟 新增：JSON 数组解析与“断尾抢救”（当文字过于密集导致 MAX_TOKENS 截断时，抢救已输出的前序坐标）
    private fun parseRegionsWithRecovery(rawContent: String): org.json.JSONArray? {
        // 1. 优先直接解析（开启 responseMimeType 后绝大多数情况直接成功）
        try {
            return org.json.JSONArray(rawContent)
        } catch (e: Exception) {}

        // 2. 尝试定位最外层方括号范围
        val startIdx = rawContent.indexOf('[')
        if (startIdx == -1) return null
        val subFromStart = rawContent.substring(startIdx)

        val endIdx = subFromStart.lastIndexOf(']')
        if (endIdx != -1) {
            try {
                return org.json.JSONArray(subFromStart.substring(0, endIdx + 1))
            } catch (e: Exception) {}
        }

        // 3. 断尾抢救：若没有闭合 ']'（被 MAX_TOKENS 掐断），向前回溯寻找最后一个完整的 '}' 并补齐 ']'
        var searchPos = subFromStart.lastIndexOf('}')
        var attempts = 0
        while (searchPos > 0 && attempts < 5) {
            try {
                val rescued = subFromStart.substring(0, searchPos + 1) + "]"
                return org.json.JSONArray(rescued)
            } catch (e: Exception) {
                searchPos = subFromStart.lastIndexOf('}', searchPos - 1)
                attempts++
            }
        }
        return null
    }

    fun translateImageWithGemini(
        bitmap: android.graphics.Bitmap,
        sourceLang: String,
        targetLang: String,
        callback: (Boolean, List<ImageRegion>, String) -> Unit
    ) {
        if (geminiApiKey.isBlank()) {
            mainHandler.post { callback(false, emptyList(), "⛔ 请先在设置中填写 Gemini API Key") }
            return
        }

        // 🛡️ 将吃 CPU 的缩放和压缩转交后台线程处理
        Thread {
            try {
                val outputStream = java.io.ByteArrayOutputStream()
                // 🌟 核心修复 2：将分辨率上限由 768 提至 1536，完美看清密集的发票和菜单
                val maxDim = 1536f
                val scale = Math.min(maxDim / bitmap.width, maxDim / bitmap.height)
                val scaledBitmap = if (scale < 1f) {
                    android.graphics.Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
                } else bitmap

                scaledBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, outputStream)
                val base64Image = android.util.Base64.encodeToString(outputStream.toByteArray(), android.util.Base64.NO_WRAP)

                // 🌟 核心修复 3：主动回收废弃的 Bitmap，断绝图片积压导致的内存泄漏
                if (scaledBitmap != bitmap) {
                    scaledBitmap.recycle()
                }

                // 🌟 空间定位强化 Prompt：对标 Gemini 2D Grounding 范式，鼓励合并段落并禁止轻率交白卷
                val sysInstruction = """
                    You are a spatial OCR and simultaneous translation engine.
                    Your task is to detect the 2D bounding boxes (box_2d) of all visible text in the image and translate each detected block into $targetLang.
                    Rules:
                    - Use normalized [ymin, xmin, ymax, xmax] integer coordinates in the 0-1000 range (y-axis first).
                    - If text is dense (like menus or receipts), group adjacent words or multi-line sentences into logical line or paragraph blocks so all text is covered cleanly without exceeding output length.
                    - Expected primary source language is $sourceLang, but detect and translate ANY visible language into $targetLang.
                    - Even if text is small, slightly blurry, tilted, handwritten, stylized, or on a noisy background, ALWAYS estimate a bounding box for every readable block. NEVER return an empty array [] unless the image genuinely contains zero text.
                """.trimIndent()

                val userPrompt = "Detect the 2D bounding boxes (box_2d) of all readable text blocks in this image, transcribe each block into original, and translate it into $targetLang."

                // 🌟 核心加固：为 Schema 字段补充 description，进一步锁定 [ymin, xmin, ymax, xmax] 坐标格式
                val responseSchema = JSONObject().apply {
                    put("type", "ARRAY")
                    put("items", JSONObject().apply {
                        put("type", "OBJECT")
                        put("properties", JSONObject().apply {
                            put("box_2d", JSONObject().apply {
                                put("type", "ARRAY")
                                put("description", "2D bounding box [ymin, xmin, ymax, xmax] as integers normalized from 0 to 1000.")
                                put("items", JSONObject().apply { put("type", "INTEGER") })
                            })
                            put("original", JSONObject().apply {
                                put("type", "STRING")
                                put("description", "Exact original text detected inside this bounding box.")
                            })
                            put("translated", JSONObject().apply {
                                put("type", "STRING")
                                put("description", "Accurate natural translation of the original text into $targetLang.")
                            })
                        })
                        put("required", org.json.JSONArray().apply {
                            put("box_2d")
                            put("original")
                            put("translated")
                        })
                    })
                }

                val isGemini3OrNewer = currentGeminiModel.contains("gemini-3", ignoreCase = true) ||
                        currentGeminiModel.contains("gemini-4", ignoreCase = true)

                val generationConfig = JSONObject().apply {
                    put("maxOutputTokens", 8192)
                    put("responseMimeType", "application/json")
                    put("responseSchema", responseSchema)
                    // 🌟 核心提精度 1：强制高分辨率视觉编码（1120 tokens），彻底消除低清抽样导致的坐标丢失
                    if (!currentGeminiModel.contains("gemini-1.", ignoreCase = true)) {
                        put("mediaResolution", "MEDIA_RESOLUTION_HIGH")
                    }
                    if (isGemini3OrNewer) {
                        // 🌟 核心提精度 2：Gemini 3/4 遵循官方建议保持默认温度（不设 0.1 防退化），并开启 LOW 级空间推理
                        if (!currentGeminiModel.contains("image", ignoreCase = true)) {
                            put("thinkingConfig", JSONObject().apply {
                                put("thinkingLevel", "LOW")
                            })
                        }
                    } else {
                        put("temperature", 0.1)
                    }
                }

                val json = JSONObject().apply {
                    put("systemInstruction", JSONObject().apply {
                        put("parts", org.json.JSONArray().put(JSONObject().apply {
                            put("text", sysInstruction)
                        }))
                    })
                    // 图片在前、指令在后，符合多模态空间定位最佳实践
                    val partsArray = org.json.JSONArray().apply {
                        put(JSONObject().apply {
                            put("inlineData", JSONObject().apply {
                                put("mimeType", "image/jpeg")
                                put("data", base64Image)
                            })
                        })
                        put(JSONObject().apply { put("text", userPrompt) })
                    }
                    put("contents", org.json.JSONArray().put(JSONObject().apply {
                        put("role", "user")
                        put("parts", partsArray)
                    }))
                    put("generationConfig", generationConfig)
                }

                val request = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/$currentGeminiModel:generateContent?key=$geminiApiKey")
                    .post(json.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                client.newCall(request).enqueue(object : Callback {
                    override fun onFailure(call: Call, e: java.io.IOException) {
                        mainHandler.post { callback(false, emptyList(), "云端失联，请检查网络设置或重试") }
                    }
                    override fun onResponse(call: Call, response: Response) {
                        val resStr = response.body?.string() ?: ""
                        mainHandler.post {
                            if (response.isSuccessful) {
                                try {
                                    val jsonObj = JSONObject(resStr)
                                    val (content, blockError, finishReason) = extractGeminiTextFromParts(jsonObj)

                                    if (blockError.isNotEmpty()) {
                                        callback(false, emptyList(), blockError)
                                        return@post
                                    }

                                    if (content.isBlank()) {
                                        val detail = when (finishReason) {
                                            "SAFETY", "PROHIBITED_CONTENT", "RECITATION", "BLOCKLIST" -> "内容触发安全策略拦截 ($finishReason)"
                                            "MAX_TOKENS" -> "图片文字过密，输出超限被截断"
                                            else -> "AI 未返回有效坐标数据"
                                        }
                                        callback(false, emptyList(), detail)
                                        return@post
                                    }

                                    // 解析坐标数组（带断尾抢救）
                                    val resultJson = parseRegionsWithRecovery(content)
                                    if (resultJson == null) {
                                        callback(false, emptyList(), "AI 未返回有效坐标数据")
                                        return@post
                                    }

                                    val regions = mutableListOf<ImageRegion>()
                                    for (i in 0 until resultJson.length()) {
                                        val item = resultJson.optJSONObject(i) ?: continue
                                        val box = item.optJSONArray("box_2d")
                                        if (box != null && box.length() == 4) {
                                            regions.add(ImageRegion(
                                                ymin = box.optInt(0, 0).coerceIn(0, 1000),
                                                xmin = box.optInt(1, 0).coerceIn(0, 1000),
                                                ymax = box.optInt(2, 0).coerceIn(0, 1000),
                                                xmax = box.optInt(3, 0).coerceIn(0, 1000),
                                                original = item.optString("original", ""),
                                                translated = item.optString("translated", "")
                                            ))
                                        }
                                    }

                                    if (regions.isEmpty()) {
                                        callback(false, emptyList(), "⛔ 图片中未识别到任何有效文字")
                                    } else {
                                        callback(true, regions, "")
                                    }
                                } catch (e: Exception) {
                                    callback(false, emptyList(), "AI 返回格式异常，解析失败")
                                }
                            } else {
                                callback(false, emptyList(), parseGeminiErrorMessage(response.code, resStr))
                            }
                        }
                    }
                })
            } catch (e: Exception) {
                mainHandler.post { callback(false, emptyList(), "图像编码失败") }
            }
        }.start()
    }

    // 🌟 新增：纯文本视觉降级翻译引擎（同步开启高分辨率识图，专治极度歪斜/艺术字）
    fun translateImagePlainTextWithGemini(
        bitmap: android.graphics.Bitmap,
        sourceLang: String,
        targetLang: String,
        callback: (Boolean, String) -> Unit
    ) {
        if (geminiApiKey.isBlank()) {
            mainHandler.post { callback(false, "⛔ 请先在设置中填写 Gemini API Key") }
            return
        }

        Thread {
            try {
                val outputStream = java.io.ByteArrayOutputStream()
                val maxDim = 1536f
                val scale = Math.min(maxDim / bitmap.width, maxDim / bitmap.height)
                val scaledBitmap = if (scale < 1f) {
                    android.graphics.Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
                } else bitmap

                scaledBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, outputStream)
                val base64Image = android.util.Base64.encodeToString(outputStream.toByteArray(), android.util.Base64.NO_WRAP)

                if (scaledBitmap != bitmap) {
                    scaledBitmap.recycle()
                }

                val sysPrompt = """
                    You are an expert OCR and simultaneous interpreter.
                    Action: Read all readable text in the provided image and translate it clearly into $targetLang (expected primary source language: $sourceLang, auto-detect if other languages appear).
                    STRICT PROTOCOLS:
                    1. Preserve natural reading order and line breaks.
                    2. Output ONLY the translated text in $targetLang. Do not include explanations or coordinates.
                    3. If no readable text exists in the image, output exactly: EMPTY
                """.trimIndent()

                val isGemini3OrNewer = currentGeminiModel.contains("gemini-3", ignoreCase = true) ||
                        currentGeminiModel.contains("gemini-4", ignoreCase = true)

                val generationConfig = JSONObject().apply {
                    put("maxOutputTokens", 8192)
                    if (!currentGeminiModel.contains("gemini-1.", ignoreCase = true)) {
                        put("mediaResolution", "MEDIA_RESOLUTION_HIGH")
                    }
                    if (!isGemini3OrNewer) {
                        put("temperature", 0.1)
                    }
                }

                val json = JSONObject().apply {
                    val partsArray = org.json.JSONArray().apply {
                        put(JSONObject().apply {
                            put("inlineData", JSONObject().apply {
                                put("mimeType", "image/jpeg")
                                put("data", base64Image)
                            })
                        })
                        put(JSONObject().apply { put("text", sysPrompt) })
                    }
                    put("contents", org.json.JSONArray().put(JSONObject().apply {
                        put("role", "user")
                        put("parts", partsArray)
                    }))
                    put("generationConfig", generationConfig)
                }

                val request = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/$currentGeminiModel:generateContent?key=$geminiApiKey")
                    .post(json.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                client.newCall(request).enqueue(object : Callback {
                    override fun onFailure(call: Call, e: java.io.IOException) {
                        mainHandler.post { callback(false, "云端失联，请检查网络设置或重试") }
                    }
                    override fun onResponse(call: Call, response: Response) {
                        val resStr = response.body?.string() ?: ""
                        mainHandler.post {
                            if (response.isSuccessful) {
                                try {
                                    val jsonObj = JSONObject(resStr)
                                    val (content, blockError, finishReason) = extractGeminiTextFromParts(jsonObj)
                                    if (blockError.isNotEmpty()) {
                                        callback(false, blockError)
                                        return@post
                                    }
                                    if (content.isBlank()) {
                                        val detail = if (finishReason == "SAFETY" || finishReason == "PROHIBITED_CONTENT") {
                                            "内容触发安全策略拦截 ($finishReason)"
                                        } else {
                                            "AI 未返回有效译文"
                                        }
                                        callback(false, detail)
                                        return@post
                                    }
                                    if (content.trim() == "EMPTY") {
                                        callback(false, "⛔ 图片中未识别到任何有效文字")
                                    } else {
                                        callback(true, content.trim())
                                    }
                                } catch (e: Exception) {
                                    callback(false, "AI 返回格式异常，解析失败")
                                }
                            } else {
                                callback(false, parseGeminiErrorMessage(response.code, resStr))
                            }
                        }
                    }
                })
            } catch (e: Exception) {
                mainHandler.post { callback(false, "图像编码失败") }
            }
        }.start()
    }
}