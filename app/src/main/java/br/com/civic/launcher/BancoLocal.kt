package br.com.civic.launcher

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Persistência local em SQLite (o do próprio Android: nenhuma biblioteca, então o app não cresce; o Room só acrescentaria tamanho
 * e um passo de compilação para o mesmo resultado aqui).
 *
 * Por que sair do SharedPreferences nas filas grandes: ele guarda tudo num único arquivo XML que é lido inteiro na primeira
 * consulta (na thread da tela, na abertura) e reescrito inteiro a cada gravação. No SQLite cada fila é uma linha: só ela é lida
 * e só ela é regravada, de forma atômica (cai a energia no meio e a linha antiga continua inteira), e a gravação sai da thread da tela.
 *
 * Uso: [ler] devolve a fila (migrando sozinho, uma vez, o que estava no SharedPreferences) e [gravar] grava em segundo plano.
 * Tabela `fila(chave, valor, atualizado_em)`; cada chave é uma lista JSON (pontos do trajeto, eventos de ignição, relatórios...).
 */
object BancoLocal {
    private class Ajudante(ctx: Context) : SQLiteOpenHelper(ctx, "civic.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE fila (chave TEXT PRIMARY KEY, valor TEXT NOT NULL, atualizado_em INTEGER NOT NULL)")
        }
        override fun onUpgrade(db: SQLiteDatabase, antiga: Int, nova: Int) {}
    }

    @Volatile private var ajudante: Ajudante? = null
    /** Gravações ainda não terminadas: quem lê logo depois de gravar em segundo plano enxerga o valor novo, não o antigo do disco. */
    private val emEspera = ConcurrentHashMap<String, String>()
    private val escritor = Executors.newSingleThreadExecutor { r -> Thread(r, "banco-local").apply { isDaemon = true } }

    private fun db(ctx: Context): SQLiteDatabase =
        (ajudante ?: synchronized(this) { ajudante ?: Ajudante(ctx.applicationContext).also { ajudante = it } }).writableDatabase

    /**
     * Lê a fila `chave`. Na primeira vez, se ela ainda estiver no SharedPreferences (`prefs`, `chavePrefs`), copia para o banco e apaga
     * de lá. Qualquer erro devolve uma lista vazia (o app segue funcionando sem a fila).
     */
    fun ler(ctx: Context, chave: String, prefs: android.content.SharedPreferences? = null, chavePrefs: String = chave): JSONArray {
        emEspera[chave]?.let { t -> runCatching { return JSONArray(t) } }
        runCatching {
            db(ctx).rawQuery("SELECT valor FROM fila WHERE chave = ?", arrayOf(chave)).use { c ->
                if (c.moveToFirst()) return JSONArray(c.getString(0))
            }
        }
        val antigo = prefs?.getString(chavePrefs, null) ?: return JSONArray()
        val lista = runCatching { JSONArray(antigo) }.getOrDefault(JSONArray())
        gravarAgora(ctx, chave, lista) // grava já: só depois de estar no banco o texto antigo pode sair do SharedPreferences
        if (existe(ctx, chave)) prefs.edit().remove(chavePrefs).apply()
        return lista
    }

    /** Grava em segundo plano (a thread da tela não espera o disco). O texto é fixado aqui, então mudar a lista depois não altera o que será gravado. */
    fun gravar(ctx: Context, chave: String, lista: JSONArray) {
        val texto = lista.toString()
        val app = ctx.applicationContext
        emEspera[chave] = texto
        escritor.execute { runCatching { escrever(app, chave, texto) }; emEspera.remove(chave, texto) }
    }

    /** Grava e só volta quando estiver no disco (para o que não pode se perder se a central apagar logo em seguida). */
    fun gravarAgora(ctx: Context, chave: String, lista: JSONArray) {
        val texto = lista.toString()
        val app = ctx.applicationContext
        emEspera[chave] = texto
        runCatching { escritor.submit { runCatching { escrever(app, chave, texto) }; emEspera.remove(chave, texto) }.get() }
    }

    private fun escrever(ctx: Context, chave: String, texto: String) {
        val v = ContentValues().apply { put("chave", chave); put("valor", texto); put("atualizado_em", System.currentTimeMillis()) }
        db(ctx).insertWithOnConflict("fila", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun existe(ctx: Context, chave: String): Boolean =
        runCatching { db(ctx).rawQuery("SELECT 1 FROM fila WHERE chave = ?", arrayOf(chave)).use { it.moveToFirst() } }.getOrDefault(false)

    /** Quantas filas e quantos bytes o banco guarda (para a tela Status). */
    fun resumo(ctx: Context): String = runCatching {
        db(ctx).rawQuery("SELECT COUNT(*), COALESCE(SUM(LENGTH(valor)), 0) FROM fila", null).use { c ->
            c.moveToFirst(); "${c.getInt(0)} fila(s), ${c.getLong(1) / 1024} KB"
        }
    }.getOrDefault("indisponível")
}
