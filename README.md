# yomudict

**Android 离线日语词典，支持 Yomitan 词典、KOReader 查词和 AnkiDroid 一键制卡。**

**Offline Japanese dictionary for Android with Yomitan dictionaries, KOReader lookup, and one-tap AnkiDroid cards.**

## 下载 · Downloads

| 文件 / File | 下载 / Download |
| --- | --- |
| Android 应用 / Android app | **[下载最新版 APK / Latest APK](https://github.com/Nymousis/yomudict-android/releases/latest/download/app-debug.apk)** |
| KOReader 插件 / Ydict plugin | **[下载最新版 Ydict ZIP / Latest plugin ZIP](https://github.com/Nymousis/yomudict-android/releases/latest/download/ydict-koreader.zip)** |

[简体中文](#简体中文) · [English](#english) · [所有版本 / All releases](https://github.com/Nymousis/yomudict-android/releases)

## 简体中文

### 功能

- 导入 Yomitan 格式 3 词典 ZIP，离线查词。支持日语活用还原、结构化释义、振假名、词频和音调图。
- 在支持 Android 选词菜单的应用里，选中文字后点 **yomudict** 弹窗查词。KOReader 用户可通过 **Ydict** 传入词语和原句。
- 配好 AnkiDroid 后，点词条上的 **＋** 添加卡片，点 **✓** 按字段规则更新已有笔记，例如追加高亮例句。

### 安装 Android 应用

1. 下载并打开上方的 APK。需要 Android 8.0 或更新版本。如果手机提示，请允许当前浏览器或文件管理器安装此应用。发布包使用 Debug 签名，只能覆盖同签名的安装。
2. 打开 **词典 / Dictionaries**，点 **＋** 导入你自己的 Yomitan 词典 ZIP，无需解压。发布包不含词典。词频和音调词典也可以在这里导入。
3. 先在应用内搜索一个词，确认能查到释义。

### 在 KOReader 中使用 Ydict

如果你想读竖排日语 EPUB，可以使用支持日文竖排（縦書き）的 [KOReader Tategumi](https://github.com/m-tky/koreader-tategumi)。

1. 解压插件 ZIP，把整个 `ydict.koplugin` 文件夹复制到 KOReader 数据目录下的 `plugins` 文件夹。Android 上常见的完整路径是 `/sdcard/koreader/plugins/ydict.koplugin`。
2. 完全退出并重开 KOReader。长按选词，在选词操作菜单里点 **Ydict**。原有的 **Dictionary** 功能仍可使用。
3. EPUB 等可重排文档支持自动传入原句和目标词位置。读不到可靠上下文时，只会传入选中的文字。[插件详情](integrations/koreader/README.md)

### 连接 AnkiDroid

1. 安装并打开 **AnkiDroid**，确认收藏可用，并准备好要使用的牌组和笔记类型。
2. 在 yomudict 打开 **设置 / Settings → Anki 卡片 / Anki Cards**。如果系统要求授权，点 **授予权限 / Grant access** 并允许访问 AnkiDroid。
3. 在 **单词 / Term** 标签下点 **＋** 新建格式，选择牌组和笔记类型。把首个字段设为 `{expression}`，释义字段可用 `{glossary}`。如果笔记类型有 **Sentence** 字段，可点 **插入字段标记 / Insert marker → 高亮例句（HTML）**，并把更新规则设为 **追加 / Append**。
4. 点 **保存并使用格式 / Save and use format**。之后查词时点绿色 **＋** 即可添加。已在当前牌组里的词会显示 **✓**，点它即可按规则更新笔记。

## English

### Features

- Import Yomitan Format 3 dictionary ZIPs for offline lookup, with Japanese deinflection, structured definitions, furigana, frequency, and pitch-accent graphs.
- Look up a selection from the Android text menu in compatible apps. In KOReader, **Ydict** can send the selected word and its source sentence.
- After setting up AnkiDroid, tap **＋** to add a card or **✓** to update an existing note, for example to append a highlighted sentence.

### Install the Android app

1. Download and open the APK above on Android 8.0 or newer. If prompted, allow your browser or file manager to install the app. The download is a debug build and can update only an installation with the same signing certificate.
2. Open **Dictionaries** and tap **＋** to import your own Yomitan dictionary ZIP as-is. Dictionaries are not bundled with the release. Import frequency and pitch-accent dictionaries here too.
3. Look up a word in yomudict to check that definitions are available.

### Use Ydict in KOReader

For vertical Japanese EPUBs (tategaki), use the [KOReader Tategumi fork](https://github.com/m-tky/koreader-tategumi).

1. Unzip the plugin and copy the entire `ydict.koplugin` folder into the `plugins` folder in your KOReader data directory. On Android, a common full path is `/sdcard/koreader/plugins/ydict.koplugin`.
2. Fully quit and relaunch KOReader. Long-press to select a word, then tap **Ydict** in the selection menu. The existing **Dictionary** action remains available.
3. Reflowable books such as EPUBs can provide the full sentence and the selected word's position. Ydict sends the selection alone when reliable context is unavailable. [Plugin details](integrations/koreader/README.md)

### Set up AnkiDroid

1. Install and open **AnkiDroid**. Make sure its collection is available and that the deck and note type you want to use exist.
2. In yomudict, open **Settings → Anki Cards**. If prompted, tap **Grant access** and allow access to AnkiDroid.
3. Tap **＋** under **Term** and choose a deck and note type. Map the first field to `{expression}` and use `{glossary}` for a definition field. If your note type has a **Sentence** field, choose **Insert marker → Highlighted sentence (HTML)** and set its update rule to **Append**.
4. Tap **Save and use format**. Tap the green **＋** on a dictionary entry to add a card. **✓** means the note already has a card in the selected deck. Tap it to update the note using the saved field rules.

---

[发布指南 / Publishing](PUBLISHING.md) · [渲染与制卡 / Rendering and Anki integration](RENDERER.md)

### 词典来源与许可 · Dictionary credits and licenses

- **JMdict, JMnedict, KANJIDIC2** — Electronic Dictionary Research and Development Group (EDRDG), CC BY-SA 4.0.
- **Tatoeba** — CC BY 2.0 FR.
- **WARODAI** — [warodai.ru](http://warodai.ru/), CC BY-NC-ND 3.0. yomudict 可导入原始 `warodai.txt` 文件。yomudict can import the original `warodai.txt` file.
