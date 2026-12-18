<!-- 基础信息行 -->
![Release](https://img.shields.io/badge/release-v5.5.2-green.svg)
![Platform](https://img.shields.io/badge/Platform-Android_9.0%2B_%28API_28%2B%29-3DDC84.svg?logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Language-Kotlin-7F52FF.svg?logo=kotlin&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-blue.svg)

<!-- 硬核技术栈行 -->
![ASR](https://img.shields.io/badge/ASR-Groq_Whisper_Large_v3-orange.svg)
![AI Engine](https://img.shields.io/badge/AI_Engine-GPT--OSS_120B_%2F_Gemini_3.1_Flash--Lite-blueviolet.svg)
![TTS Engine](https://img.shields.io/badge/TTS-Microsoft_Edge_Cluster-0078D4.svg)

# 🎙️ KANE Face-to-Face APP

> **面对面聊天翻译，支持语音说话、拍照识别和 AI 自动翻译【手机 APP】。**
---

### ✨ 核心亮点：
- **🎙️ 双向极速对讲**：按住即说，松开即译（直接发音），专为面对面无障碍沟通设计，超强的语音识别灵敏度。
- **👁️ 视觉拍照破译**：拍照或上传图片，AI 自动翻译，还支持直接朗读。
- **🗣️ 同声翻译**：按住“同传”按钮即可启动，它能一边听对方说话，一边在后台实时翻译并同步播放声音。区别于单句模式的“说完一整句话，然后等它翻译、播放”，而是能做到真正的“一边说一边翻译”。  
             ⚠️ 注意： 使用【同传】功能时，请务必佩戴耳机！ 目前同传功能主要是针对于把“对方语言”实时翻译成“我方语言”，实时翻译的结果音频流总是从耳机播放。（这个实测语音识别灵敏度略低于单句模式） 
- 🔈 外放/🎧耳机：一键切换与独立音量滑条。带耳机听歌时若需与老外交流，切换外放即可将翻译声通过喇叭播放给对方；而同传翻译声音则始终留在耳机中。在面对一群老外时，带上耳机按住（上半屏-对方）语音录制按钮，可“悄悄”听老外在说什么，翻译之声在耳机内响起，安静丝滑。
- 🎤🎤🎤【注：无论你是否插了耳机或者连接蓝牙耳机，语音采集的都是手机机身的MIC，所以应总是对着手机机身MIC说话，而不是耳机MIC，这才能保证声音稳定采集。】
- 
- **📱 全屏大字报**：双击翻译气泡即可唤出高对比度大字展示，支持双指缩放，方便展示给对方看。
- **🛡️ 幻听防火墙**：内置底噪过滤算法，自动屏蔽 AI 偶尔产生的“幻觉字幕”，100% 净化对话流。

注意，初次安装需要打开设置版面，有3处需要填写，软件才能正常工作。你需要自己申请API KEY（免费的，2家，分别是Groq与Google，使用Google账号即可）,点击官网链接，进入官网之后，创建API KEY 然后复制粘贴回软件的API key输入框，保存。暗号是防止滥用TTS服务的，安全列表里已备注，填入即可（实在要找不到暗号可以在软件里发EMAIL联系KANE获取）。
软件设置面板最下方有详细的使用说明【无论如何推荐你看看，这软件一定能够帮到你，我希望如此。祝愉快🙂！】。


<img width="1261" height="865" alt="屏幕截图 2026-06-06 222554" src="https://github.com/user-attachments/assets/cb97d9c4-eb4f-40f4-9d39-88f13c03eb67" />

### 🌐 支持的 31 种语言列表 (31 Supported Languages)
本款 App 内置多模态 AI 引擎，支持全球 31 种主流语种的双向语音识别、文本翻译、OCR 提取翻译与语音高保真播报：

#### 🌏 亚洲地区 (11 种)
- 中文 (Chinese / Mandarin)
- 粤语 (Cantonese)
- 日语 (Japanese)
- 韩语 (Korean)
- 泰语 (Thai)
- 越南语 (Vietnamese)
- 印尼语 (Indonesian)
- 印地语 (Hindi)
- 孟加拉语 (Bengali)
- 菲律宾语 (Filipino)
- 蒙古语 (Mongolian)

#### 🌍 欧美地区 (18 种)
- 英语 (English)
- 法语 (French)
- 德语 (German)
- 西班牙语 (Spanish)
- 意大利语 (Italian)
- 葡萄牙语 (Portuguese)
- 俄语 (Russian)
- 乌克兰语 (Ukrainian)
- 波兰语 (Polish)
- 荷兰语 (Dutch)
- 瑞典语 (Swedish)
- 匈牙利语 (Hungarian)
- 克罗地亚语 (Croatian)
- 塞尔维亚语 (Serbian)
- 斯洛伐克语 (Slovak)
- 立陶宛语 (Lithuanian)
- 格鲁吉亚语 (Georgian)
- 亚美尼亚语 (Armenian - 注：因微软官方音色限制，此语种暂不支持语音播报)

#### 🕌 中东与非洲地区 (2 种)
- 阿拉伯语 (Arabic)
- 斯瓦希里语 (Swahili)

#### 🔖隐私与安全提示
- 切勿输入敏感信息：请勿使用本软件翻译任何机密、敏感或个人隐私内容（如商业机密、内部未公开文件、账号密码、身份及财务信息等）。
- 开发者侧零留存：本应用及开发者不会收集、记录或存储您输入的任何翻译文本（注：历史记录仅保存在您的本地设备中）。
- 第三方云端处理说明：为实现翻译功能，您输入的文本必须经由网络发送至第三方 AI 服务商（Groq / Google）的云端接口进行处理。请注意，在免费接口配额下，部分服务商（如 Google Gemini 免费版）可能会依据其条款将请求内容用于产品改进或模型训练。
- 相关条款：使用本软件即表示您知悉并同意上述数据传输方式。关于数据的具体处理规则，请参阅《Groq 隐私政策》与《Google Gemini API 附加服务条款》。
