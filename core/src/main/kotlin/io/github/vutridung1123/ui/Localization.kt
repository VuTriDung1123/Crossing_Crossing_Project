package io.github.vutridung1123.ui

import io.github.vutridung1123.meta.save.QuestRecord
import io.github.vutridung1123.meta.save.QuestType
import io.github.vutridung1123.sim.state.DailyModifier

/**
 * Full VI / EN / JP localization (GDD 10.1 M4).
 */
class Localization(initialLang: String = "vi") {
    var lang: String = initialLang.lowercase()
        private set

    fun setLanguage(code: String) {
        lang = when (code.lowercase()) {
            "en" -> "en"
            "jp", "ja" -> "jp"
            else -> "vi"
        }
    }

    fun t(key: String): String {
        val map = when (lang) {
            "en" -> EN
            "jp" -> JP
            else -> VI
        }
        return map[key] ?: EN[key] ?: key
    }

    fun questTitle(q: QuestRecord): String = when (lang) {
        "en" -> when (q.type) {
            QuestType.REACH_SCORE -> "Reach score ${q.target} in one run"
            QuestType.COLLECT_COINS -> "Collect ${q.target} coins"
            QuestType.TOTAL_JUMPS -> "Jump ${q.target} times"
            QuestType.PLAY_RUNS -> "Play ${q.target} runs"
            QuestType.STAND_ON_TURTLES -> "Ride ${q.target} diving turtle groups"
            QuestType.TRIGGER_FEVER -> "Trigger FEVER ${q.target} time(s)"
        }
        "jp" -> when (q.type) {
            QuestType.REACH_SCORE -> "1ゲームでスコア${q.target}達成"
            QuestType.COLLECT_COINS -> "コインを${q.target}枚集める"
            QuestType.TOTAL_JUMPS -> "${q.target}回ジャンプする"
            QuestType.PLAY_RUNS -> "${q.target}回プレイする"
            QuestType.STAND_ON_TURTLES -> "カメの群れに${q.target}回乗る"
            QuestType.TRIGGER_FEVER -> "フィーバーを${q.target}回発動"
        }
        else -> when (q.type) {
            QuestType.REACH_SCORE -> "Đạt ${q.target} điểm trong 1 ván"
            QuestType.COLLECT_COINS -> "Thu thập ${q.target} xu"
            QuestType.TOTAL_JUMPS -> "Thực hiện ${q.target} cú nhảy"
            QuestType.PLAY_RUNS -> "Chơi ${q.target} ván"
            QuestType.STAND_ON_TURTLES -> "Đứng trên ${q.target} đàn rùa"
            QuestType.TRIGGER_FEVER -> "Kích hoạt FEVER ${q.target} lần"
        }
    }

    fun modifierLabel(mod: DailyModifier): String = when (lang) {
        "en" -> when (mod) {
            DailyModifier.NO_LONG_LOGS -> "No Long Logs"
            DailyModifier.SPEED_1_5X -> "Speed 1.5x"
            DailyModifier.RAILS_AND_RIVERS -> "Rails & Rivers Only"
            DailyModifier.NONE -> "Standard"
        }
        "jp" -> when (mod) {
            DailyModifier.NO_LONG_LOGS -> "長い丸太なし"
            DailyModifier.SPEED_1_5X -> "スピード 1.5倍"
            DailyModifier.RAILS_AND_RIVERS -> "線路と川のみ"
            DailyModifier.NONE -> "通常"
        }
        else -> when (mod) {
            DailyModifier.NO_LONG_LOGS -> "Không có gỗ dài"
            DailyModifier.SPEED_1_5X -> "Tốc độ 1.5x"
            DailyModifier.RAILS_AND_RIVERS -> "Toàn đường ray & sông"
            DailyModifier.NONE -> "Tiêu chuẩn"
        }
    }

    companion object {
        private val VI = mapOf(
            "app.title" to "CROSSY JOURNEY",
            "menu.best" to "KỶ LỤC",
            "menu.play" to "CHƠI NGAY",
            "menu.hint_mobile" to "Chạm hoặc vuốt để nhảy ngay!",
            "menu.hint_desktop" to "Bấm W / ↑ / Space để chơi ngay! (F9: 9:16)",
            "menu.chars" to "NHÂN VẬT",
            "menu.gacha" to "GACHA",
            "menu.shop" to "CỬA HÀNG",
            "menu.quests" to "NHIỆM VỤ",
            "menu.modes" to "CHẾ ĐỘ",
            "menu.settings" to "CÀI ĐẶT",
            "menu.gift" to "QUÀ 4H",
            "menu.login" to "ĐIỂM DANH",
            "hud.fever" to "FEVER!",
            "hud.streak" to "CHUỖI",
            "hud.siren" to "! XE KHẨN CẤP !",
            "hud.ftue_hint" to "HƯỚNG DẪN: Chạm/W để nhảy tiến • Né xe & nhảy lên gỗ trôi!",
            "pause.title" to "TẠM DỪNG",
            "pause.resume" to "TIẾP TỤC",
            "pause.home" to "TRANG CHỦ",
            "revive.title" to "HỒI SINH?",
            "revive.ad" to "XEM QUẢNG CÁO (MIỄN PHÍ)",
            "revive.gem" to "DÙNG 5 ĐÁ QUÝ",
            "revive.skip" to "Bỏ qua",
            "revive.net_err" to "Lỗi mạng! Chưa trừ lượt, thử lại hoặc bỏ qua.",
            "gameover.title" to "KẾT THÚC!",
            "gameover.score" to "ĐIỂM",
            "gameover.best" to "KỶ LỤC",
            "gameover.x2coins" to "NHẬN x2 XU (QUẢNG CÁO)",
            "gameover.share" to "CHIA SẺ ẢNH",
            "gameover.retry" to "CHƠI LẠI",
            "gameover.home" to "TRANG CHỦ",
            "common.close" to "ĐÓNG",
            "common.claim" to "NHẬN",
            "common.claimed" to "ĐÃ NHẬN",
            "common.equip" to "CHỌN",
            "common.equipped" to "ĐANG DÙNG",
            "common.buy" to "MUA",
            "common.upgrade" to "NÂNG CẤP",
            "common.max" to "TỐI ĐA",
            "gacha.title" to "MÁY QUAY NHÂN VẬT",
            "gacha.standard" to "QUAY THƯỜNG (100 XU)",
            "gacha.premium" to "QUAY CAO CẤP (20 ĐÁ QUÝ)",
            "gacha.free50" to "XEM ADS +50 XU",
            "gacha.new" to "NHÂN VẬT MỚI!",
            "gacha.dup" to "TRÙNG LẶP -> HOÀN MẢNH",
            "shop.title" to "CỬA HÀNG & NÂNG CẤP",
            "shop.powerups" to "NÂNG CẤP VẬT PHẨM",
            "shop.iap" to "GÓI ƯU ĐÃI & ĐÁ QUÝ",
            "shop.iap.starter_pack" to "Gói Khởi Đầu (Epic + 500 Xu + Xóa Ads)",
            "shop.iap.remove_ads" to "Xóa Quảng Cáo Xen Kẽ",
            "shop.iap.season_pass" to "Season Pass Cao Cấp",
            "shop.iap.gems_small" to "60 Đá Quý",
            "shop.iap.gems_medium" to "350 Đá Quý",
            "shop.iap.gems_large" to "1200 Đá Quý",
            "shop.iap.gems_mega" to "4800 Đá Quý",
            "quests.title" to "NHIỆM VỤ & SEASON PASS",
            "quests.daily" to "NHIỆM VỤ NGÀY",
            "quests.weekly" to "NHIỆM VỤ TUẦN",
            "quests.pass" to "SEASON PASS (30 MỐC)",
            "quests.reroll" to "ĐỔI",
            "modes.title" to "CHẾ ĐỘ CHƠI & GIẢI ĐẤU",
            "modes.classic" to "CLASSIC VÔ TẬN",
            "modes.daily" to "THỬ THÁCH MỖI NGÀY",
            "modes.time_attack" to "ĐUA TỐC ĐỘ (60s)",
            "modes.ghost" to "ĐUA BÓNG MA (PB)",
            "modes.league" to "BẢNG HẠNG TUẦN (TOP 5 THĂNG HẠNG)",
            "settings.title" to "CÀI ĐẶT",
            "settings.bgm" to "Nhạc nền (BGM)",
            "settings.sfx" to "Âm thanh (SFX)",
            "settings.haptics" to "Rung phản hồi",
            "settings.weather" to "Thời tiết & Ngày/Đêm",
            "settings.reduced" to "Giảm rung màn hình",
            "settings.colorblind" to "Hỗ trợ mù màu",
            "settings.lang" to "Ngôn ngữ",
            "settings.cloud" to "ĐỒNG BỘ CLOUD SAVE",
            "settings.ftue" to "CHƠI LẠI HƯỚNG DẪN"
        )

        private val EN = mapOf(
            "app.title" to "CROSSY JOURNEY",
            "menu.best" to "BEST",
            "menu.play" to "PLAY NOW",
            "menu.hint_mobile" to "Tap or swipe anywhere to hop!",
            "menu.hint_desktop" to "Press W / ↑ / Space to play! (F9: 9:16)",
            "menu.chars" to "ROSTER",
            "menu.gacha" to "GACHA",
            "menu.shop" to "SHOP",
            "menu.quests" to "QUESTS",
            "menu.modes" to "MODES",
            "menu.settings" to "SETTINGS",
            "menu.gift" to "4H GIFT",
            "menu.login" to "DAILY",
            "hud.fever" to "FEVER!",
            "hud.streak" to "STREAK",
            "hud.siren" to "! EMERGENCY !",
            "hud.ftue_hint" to "TUTORIAL: Tap/W to hop forward • Dodge cars & ride floating logs!",
            "pause.title" to "PAUSED",
            "pause.resume" to "RESUME",
            "pause.home" to "MAIN MENU",
            "revive.title" to "REVIVE?",
            "revive.ad" to "WATCH AD (FREE)",
            "revive.gem" to "USE 5 GEMS",
            "revive.skip" to "Skip",
            "revive.net_err" to "Network error! No attempt lost — retry or skip.",
            "gameover.title" to "GAME OVER",
            "gameover.score" to "SCORE",
            "gameover.best" to "BEST",
            "gameover.x2coins" to "DOUBLE COINS (AD)",
            "gameover.share" to "SHARE SNAPSHOT",
            "gameover.retry" to "PLAY AGAIN",
            "gameover.home" to "HOME",
            "common.close" to "CLOSE",
            "common.claim" to "CLAIM",
            "common.claimed" to "CLAIMED",
            "common.equip" to "EQUIP",
            "common.equipped" to "EQUIPPED",
            "common.buy" to "BUY",
            "common.upgrade" to "UPGRADE",
            "common.max" to "MAX",
            "gacha.title" to "PRIZE MACHINE",
            "gacha.standard" to "STANDARD SPIN (100 COINS)",
            "gacha.premium" to "PREMIUM SPIN (20 GEMS)",
            "gacha.free50" to "WATCH AD +50 COINS",
            "gacha.new" to "NEW CHARACTER!",
            "gacha.dup" to "DUPLICATE -> TOKENS",
            "shop.title" to "SHOP & UPGRADES",
            "shop.powerups" to "POWER-UP UPGRADES",
            "shop.iap" to "BUNDLES & GEMS",
            "shop.iap.starter_pack" to "Starter Pack (Epic + 500 Coins + No Ads)",
            "shop.iap.remove_ads" to "Remove Interstitial Ads",
            "shop.iap.season_pass" to "Premium Season Pass",
            "shop.iap.gems_small" to "60 Gems",
            "shop.iap.gems_medium" to "350 Gems",
            "shop.iap.gems_large" to "1200 Gems",
            "shop.iap.gems_mega" to "4800 Gems",
            "quests.title" to "QUESTS & SEASON PASS",
            "quests.daily" to "DAILY QUESTS",
            "quests.weekly" to "WEEKLY QUESTS",
            "quests.pass" to "SEASON PASS (30 TIERS)",
            "quests.reroll" to "REROLL",
            "modes.title" to "MODES & WEEKLY LEAGUE",
            "modes.classic" to "CLASSIC ENDLESS",
            "modes.daily" to "DAILY CHALLENGE",
            "modes.time_attack" to "TIME ATTACK (60s)",
            "modes.ghost" to "GHOST RACE (PB)",
            "modes.league" to "WEEKLY LEAGUE (TOP 5 PROMOTE)",
            "settings.title" to "SETTINGS",
            "settings.bgm" to "Music (BGM)",
            "settings.sfx" to "Sound FX",
            "settings.haptics" to "Haptics",
            "settings.weather" to "Weather & Day/Night",
            "settings.reduced" to "Reduced Motion",
            "settings.colorblind" to "Colorblind Mode",
            "settings.lang" to "Language",
            "settings.cloud" to "SYNC CLOUD SAVE",
            "settings.ftue" to "REPLAY TUTORIAL"
        )

        private val JP = mapOf(
            "app.title" to "CROSSY JOURNEY",
            "menu.best" to "ベスト",
            "menu.play" to "プレイ",
            "menu.hint_mobile" to "タップまたはスワイプでジャンプ!",
            "menu.hint_desktop" to "W / ↑ / Space でスタート! (F9: 9:16)",
            "menu.chars" to "キャラ",
            "menu.gacha" to "ガチャ",
            "menu.shop" to "ショップ",
            "menu.quests" to "クエスト",
            "menu.modes" to "モード",
            "menu.settings" to "設定",
            "menu.gift" to "4Hギフト",
            "menu.login" to "ログイン",
            "hud.fever" to "フィーバー!",
            "hud.streak" to "コンボ",
            "hud.siren" to "! 緊急車両 !",
            "hud.ftue_hint" to "ガイド: タップ/Wで前進 • 車を避けて丸太に乗ろう!",
            "pause.title" to "一時停止",
            "pause.resume" to "再開",
            "pause.home" to "メニュー",
            "revive.title" to "コンティニュー?",
            "revive.ad" to "広告を見て復活 (無料)",
            "revive.gem" to "ジェム5個で復活",
            "revive.skip" to "スキップ",
            "revive.net_err" to "通信エラー! コインは保持されます。",
            "gameover.title" to "ゲームオーバー",
            "gameover.score" to "スコア",
            "gameover.best" to "ベスト",
            "gameover.x2coins" to "コイン2倍 (広告)",
            "gameover.share" to "写真をシェア",
            "gameover.retry" to "もう一度",
            "gameover.home" to "ホーム",
            "common.close" to "閉じる",
            "common.claim" to "受取",
            "common.claimed" to "受取済",
            "common.equip" to "装備",
            "common.equipped" to "装備中",
            "common.buy" to "購入",
            "common.upgrade" to "強化",
            "common.max" to "最大",
            "gacha.title" to "プライズマシン",
            "gacha.standard" to "通常ガチャ (100コイン)",
            "gacha.premium" to "プレミアム (20ジェム)",
            "gacha.free50" to "広告で+50コイン",
            "gacha.new" to "新キャラ獲得!",
            "gacha.dup" to "重複 -> トークン還元",
            "shop.title" to "ショップ & 強化",
            "shop.powerups" to "パワーアップ強化",
            "shop.iap" to "パック & ジェム",
            "shop.iap.starter_pack" to "スターターパック (Epic+500コイン+広告削除)",
            "shop.iap.remove_ads" to "インタースティシャル広告削除",
            "shop.iap.season_pass" to "プレミアムシーズンパス",
            "shop.iap.gems_small" to "60ジェム",
            "shop.iap.gems_medium" to "350ジェム",
            "shop.iap.gems_large" to "1200ジェム",
            "shop.iap.gems_mega" to "4800ジェム",
            "quests.title" to "クエスト & パス",
            "quests.daily" to "デイリークエスト",
            "quests.weekly" to "ウィークリークエスト",
            "quests.pass" to "シーズンパス (30段階)",
            "quests.reroll" to "変更",
            "modes.title" to "ゲームモード & リーグ",
            "modes.classic" to "クラシック無限",
            "modes.daily" to "デイリーチャレンジ",
            "modes.time_attack" to "タイムアタック (60秒)",
            "modes.ghost" to "ゴースト対戦 (PB)",
            "modes.league" to "週間リーグ (上位5名昇格)",
            "settings.title" to "設定",
            "settings.bgm" to "BGM音量",
            "settings.sfx" to "効果音音量",
            "settings.haptics" to "振動",
            "settings.weather" to "天気・昼夜演出",
            "settings.reduced" to "画面揺れ軽減",
            "settings.colorblind" to "色覚サポート",
            "settings.lang" to "言語",
            "settings.cloud" to "クラウド同期",
            "settings.ftue" to "チュートリアル再体験"
        )
    }
}
