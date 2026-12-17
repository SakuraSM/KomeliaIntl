package snd.komelia.db.tables

import org.jetbrains.exposed.v1.core.Table

object AppSettingsTable : Table("AppSettings") {
    val version = integer("version")
    val username = text("username")
    val serverUrl = text("serverUrl")
    val lanServerUrl = text("lan_server_url")
    val lanAutoSwitchEnabled = bool("lan_auto_switch_enabled")
    val cardWidth = integer("card_width")
    val seriesPageLoadSize = integer("series_page_load_size")

    val bookPageLoadSize = integer("book_page_load_size")
    val bookListLayout = text("book_list_layout")
    val appTheme = text("app_theme")
    val appLanguage = text("app_language").nullable()
    val surfaceStyle = text("surface_style")
    val reduceTransparency = bool("reduce_transparency")

    val checkForUpdatesOnStartup = bool("check_for_updates_on_startup")

    //FIXME Android doesn't support JDBC 4.1.
    // timestamp field type uses java.sql.ResultSet.getObject(int columnIndex, Class<T> type)
    // which does not exist on Android. why???
    val updateLastCheckedTimestamp = text("update_last_checked_timestamp").nullable()
    val updateLastCheckedReleaseVersion = text("update_last_checked_release_version").nullable()
    val updateDismissedVersion = text("update_dismissed_version").nullable()

    val readerKeepScreenOn = bool("reader_keep_screen_on")
    val readerScreenBrightness = float("reader_screen_brightness").nullable()
    val readerStatusBarEnabled = bool("reader_status_bar_enabled")

    override val primaryKey = PrimaryKey(version)
}
