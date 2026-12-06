package id.sch.osis.paperless.data

/**
 * Konfigurasi proyek Supabase untuk My SeeHear.
 *
 * Cara mengisi:
 * 1. Buka https://supabase.com/dashboard -> pilih proyek Anda -> Project Settings -> API.
 * 2. Salin "Project URL" ke [URL] dan "anon / public key" ke [ANON_KEY].
 * 3. Jalankan script `supabase/schema.sql` di Supabase SQL Editor.
 */
object SupabaseConfig {
    const val URL: String = "https://YOUR_PROJECT_ID.supabase.co"
    const val ANON_KEY: String = "YOUR_SUPABASE_ANON_KEY"

    val isConfigured: Boolean
        get() = URL.startsWith("https://") &&
            !URL.contains("YOUR_PROJECT_ID") &&
            ANON_KEY.isNotBlank() &&
            !ANON_KEY.contains("YOUR_SUPABASE_ANON_KEY")
}
