package com.anon.privacy.ui.viewmodel

/** One selectable browser user-agent preset. */
data class UserAgentPreset(
    val id: String,
    val label: String,
    val detail: String,
    val userAgent: String,
)

const val CUSTOM_USER_AGENT_ID = "custom"

val USER_AGENT_PRESETS: List<UserAgentPreset> = listOf(
    UserAgentPreset(
        id = "pixel-8-pro-chrome",
        label = "Pixel 8 Pro",
        detail = "Android 14 · Chrome Mobile",
        userAgent = """Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36""",
    ),
    UserAgentPreset(
        id = "galaxy-s24-chrome",
        label = "Samsung Galaxy S24",
        detail = "Android 14 · Chrome Mobile",
        userAgent = """Mozilla/5.0 (Linux; Android 14; SM-S921B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36""",
    ),
    UserAgentPreset(
        id = "galaxy-tab-s9-chrome",
        label = "Samsung Galaxy Tab S9",
        detail = "Android 14 · Chrome Tablet",
        userAgent = """Mozilla/5.0 (Linux; Android 14; SM-X710) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36""",
    ),
    UserAgentPreset(
        id = "iphone-15-safari",
        label = "iPhone 15",
        detail = "iOS 17 · Safari Mobile",
        userAgent = """Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1""",
    ),
    UserAgentPreset(
        id = "ipad-safari",
        label = "iPad",
        detail = "iPadOS 17 · Safari",
        userAgent = """Mozilla/5.0 (iPad; CPU OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1""",
    ),
    UserAgentPreset(
        id = "windows-11-chrome",
        label = "Windows 11 PC",
        detail = "Windows · Chrome Desktop",
        userAgent = """Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36""",
    ),
    UserAgentPreset(
        id = "windows-11-edge",
        label = "Windows 11 PC",
        detail = "Windows · Microsoft Edge",
        userAgent = """Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36 Edg/126.0.0.0""",
    ),
    UserAgentPreset(
        id = "windows-firefox",
        label = "Windows PC",
        detail = "Windows · Firefox Desktop",
        userAgent = """Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:127.0) Gecko/20100101 Firefox/127.0""",
    ),
    UserAgentPreset(
        id = "macos-safari",
        label = "Mac",
        detail = "macOS · Safari Desktop",
        userAgent = """Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15""",
    ),
    UserAgentPreset(
        id = "macos-chrome",
        label = "Mac",
        detail = "macOS · Chrome Desktop",
        userAgent = """Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36""",
    ),
    UserAgentPreset(
        id = "ubuntu-chrome",
        label = "Ubuntu PC",
        detail = "Linux · Chrome Desktop",
        userAgent = """Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36""",
    ),
    UserAgentPreset(
        id = "ubuntu-firefox",
        label = "Ubuntu PC",
        detail = "Linux · Firefox Desktop",
        userAgent = """Mozilla/5.0 (X11; Linux x86_64; rv:127.0) Gecko/20100101 Firefox/127.0""",
    ),
)
