# Reglas de R8 propias de Espirolateros (versión release).
#
# kotlinx.serialization, Ktor, Supabase, Compose y AndroidX ya traen sus
# propias reglas dentro de las librerías. Aquí solo va lo que falte al
# compilar o al probar la release: si R8 se queja de clases que faltan, deja
# las reglas sugeridas en app/build/outputs/mapping/release/missing_rules.txt.
