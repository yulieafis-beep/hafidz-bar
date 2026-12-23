package id.fisbot69.iosstatusbar

object PrefsKeys {
    const val PREFS_NAME = "ios_statusbar_prefs"

    // 1. Kecepatan jaringan
    const val NETSPEED_ENABLED = "netspeed_enabled"
    const val NETSPEED_POS = "netspeed_pos" // "left", "right_before_icons", "hidden"
    const val NETSPEED_SIZE_SP = "netspeed_size_sp"

    // 2. Custom teks 4G
    const val LABEL_4G_TEXT = "label_4g_text"
    const val LABEL_4G_SIZE_SP = "label_4g_size_sp"

    // 3. Baterai pill
    const val PILL_WIDTH_DP = "pill_width_dp"
    const val PILL_HEIGHT_DP = "pill_height_dp"
    const val PILL_CHARGE_ANIM = "pill_charge_anim"

    // 4. Sudut lengkung (Corner Radius)
    const val CORNER_ENABLED = "corner_enabled"
    const val CORNER_RADIUS_DP = "corner_radius_dp"
    const val CORNER_TOP_ONLY = "corner_top_only"
}
