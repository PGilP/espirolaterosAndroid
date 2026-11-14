package com.espirolateros.app.datos

import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.serializer.KotlinXSerializer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonPrimitive

// === FAVORITOS (Supabase) ===
// Port de js/favoritos.js: autenticación (email + contraseña) y CRUD de la
// tabla `favoritos`, la misma que usa la versión web. Guarda filas en bruto
// (patrón/ángulos como texto); segmentos y miniaturas se recalculan fuera.

// La URL y la "publishable key" NO son secretas: están pensadas para ir en
// código de cliente. La seguridad real la dan las políticas de Row Level
// Security de la tabla (cada usuario solo ve y modifica sus propias filas).
private const val SUPABASE_URL = "https://knqjxxwvoeecglyygfnj.supabase.co"
private const val SUPABASE_PUBLISHABLE_KEY = "sb_publishable_j6AMkaxIHxM7EmCqkAH-Ng_n7sGTDhA"

/** Fila de `favoritos`. `radioEsquina` va en escala 0-100, como en la web. */
@Serializable
data class FilaFavorito(
    // El tipo de la clave (número o uuid) no importa aquí: solo se reenvía.
    val id: JsonElement? = null,
    val patron: String = "",
    // Vacío = patrón complejo (el ángulo viaja dentro de `patron`).
    val grados: String = "",
    val color: String = "#000000",
    val grosor: Int = 1,
    val esquinas: String = "rectas",
    @SerialName("radio_esquina") val radioEsquina: Int = 60,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class NuevoFavorito(
    val patron: String,
    val grados: String,
    val color: String,
    val grosor: Int,
    val esquinas: String,
    @SerialName("radio_esquina") val radioEsquina: Int,
)

sealed interface ResultadoAgregar {
    data object Ok : ResultadoAgregar
    /** Postgres rechazó el insert por unique(user_id, patron, grados). */
    data object YaExiste : ResultadoAgregar
    data class Error(val mensaje: String) : ResultadoAgregar
}

sealed interface ResultadoRegistro {
    data object Listo : ResultadoRegistro
    /** Supabase exige confirmar el email antes de poder entrar. */
    data object NecesitaConfirmar : ResultadoRegistro
    data class Error(val mensaje: String) : ResultadoRegistro
}

class RepositorioFavoritos {

    private val cliente = createSupabaseClient(SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY) {
        // La tabla tiene columnas que aquí no se usan (user_id) y puede traer
        // nulos en columnas con valor por defecto.
        defaultSerializer = KotlinXSerializer(Json { ignoreUnknownKeys = true; coerceInputValues = true })
        install(Auth)
        install(Postgrest)
    }

    /** Email del usuario conectado, o null si no hay sesión. La sesión se guarda sola entre arranques. */
    val emailSesion: Flow<String?> = cliente.auth.sessionStatus
        .map { estado -> (estado as? SessionStatus.Authenticated)?.session?.user?.email }
        .distinctUntilChanged()

    private fun mensajeDe(e: Exception): String = e.message?.lineSequence()?.firstOrNull()?.takeIf { it.isNotBlank() }
        ?: "Error desconocido"

    /** Filas del usuario, de la más antigua a la más reciente. */
    suspend fun cargar(): Result<List<FilaFavorito>> = try {
        // El orden se aplica aquí y no en la consulta: en este proyecto de
        // Supabase pedir order=created_at devuelve una lista vacía (ver el
        // comentario de cargarFavoritos() en la web).
        val filas = cliente.from("favoritos").select().decodeList<FilaFavorito>()
        Result.success(filas.sortedBy { it.createdAt ?: "" })
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun agregar(fila: NuevoFavorito): ResultadoAgregar = try {
        cliente.from("favoritos").insert(fila)
        ResultadoAgregar.Ok
    } catch (e: RestException) {
        // 23505 (unique_violation) llega de PostgREST como HTTP 409 Conflict.
        if (e.statusCode == 409) ResultadoAgregar.YaExiste else ResultadoAgregar.Error(mensajeDe(e))
    } catch (e: Exception) {
        ResultadoAgregar.Error(mensajeDe(e))
    }

    /** Devuelve el mensaje de error, o null si fue bien. */
    suspend fun quitar(fila: FilaFavorito): String? {
        val id = fila.id?.jsonPrimitive?.content ?: return "El favorito no tiene identificador."
        return try {
            cliente.from("favoritos").delete { filter { eq("id", id) } }
            null
        } catch (e: Exception) {
            mensajeDe(e)
        }
    }

    /** Devuelve el mensaje de error, o null si fue bien. */
    suspend fun iniciarSesion(email: String, contrasena: String): String? = try {
        cliente.auth.signInWith(Email) {
            this.email = email
            password = contrasena
        }
        null
    } catch (e: Exception) {
        mensajeDe(e)
    }

    suspend fun registrar(email: String, contrasena: String): ResultadoRegistro = try {
        cliente.auth.signUpWith(Email) {
            this.email = email
            password = contrasena
        }
        // Sin confirmación por correo, el registro ya deja la sesión iniciada.
        if (cliente.auth.currentSessionOrNull() != null) ResultadoRegistro.Listo
        else ResultadoRegistro.NecesitaConfirmar
    } catch (e: Exception) {
        ResultadoRegistro.Error(mensajeDe(e))
    }

    suspend fun cerrarSesion() {
        try {
            cliente.auth.signOut()
        } catch (e: Exception) {
            // Sin red la sesión local se borra igualmente.
        }
    }
}
