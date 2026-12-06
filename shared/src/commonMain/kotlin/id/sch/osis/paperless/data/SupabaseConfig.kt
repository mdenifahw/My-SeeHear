package id.sch.osis.paperless.data

/**
 * Konfigurasi proyek Supabase resmi untuk My SeeHear (OSIS 15).
 */
object SupabaseConfig {
    const val URL: String = "https://fvwrrsetgjtclducypsw.supabase.co"
    const val ANON_KEY: String = "sb_publishable_FXJbEXJZKa6JaTkcgv4nIw_Z7u5h9JL"

    val isConfigured: Boolean
        get() = URL.startsWith("https://") && ANON_KEY.isNotBlank()
}
