package com.yang.reminder.ui.theme

import androidx.compose.ui.graphics.Color

/*
 * 纸面调色板：只有「纸、卡片、墨、灰、警示红」五类，没有任何彩色。
 * 逐条对比度都已算过（写在注释里），全部 ≥ 4.5:1。
 *
 * 分层规则：底色是分组的纸，卡片是浮在上面的白，墨只用于正文与选中态，
 * 红只用于「时间紧 / 会丢东西」这一件事。
 */

// 浅色（纸面）
val PaperBackground = Color(0xFFF1F0EC) // 分组底
val PaperSurface = Color(0xFFFFFFFF)    // 卡片
val PaperInk = Color(0xFF17171A)        // 17.9:1
val PaperInkSoft = Color(0xFF5F5F63)    // 6.4:1 于白卡
val PaperMuted = Color(0xFF6B6B70)      // 4.65:1 于纸面
val PaperHairline = Color(0xFFE2E0DA)
val PaperUrgent = Color(0xFFB8432C)     // 5.42:1 于白卡
val PaperFill = Color(0x1A787880)       // rgba(120,120,128,.10) 控件填充

// 深色（墨面）
val InkBackground = Color(0xFF0E0E10)
val InkSurface = Color(0xFF1C1C1E)
val InkInk = Color(0xFFECECED)          // 14.4:1 于卡片
val InkSoft = Color(0xFF9C9CA2)         // 6.2:1
val InkMuted = Color(0xFF8E8E93)        // 5.9:1
val InkHairline = Color(0xFF2E2E31)
val InkUrgent = Color(0xFFD9705A)       // 5.2:1
val InkFill = Color(0x38787880)         // rgba(120,120,128,.22)
