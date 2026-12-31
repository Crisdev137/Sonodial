# Sonodial nativo (Kotlin)

App nativa de Android. La app web sigue en la rama `main`, sin cambios.

- `app/src/main/java/com/sonodial/player/Rules.kt`: calidad, filtro de audio que no es música, colores. Sin Android, con pruebas.
- `Library.kt`: encuentra la música del celular y se entera sola cuando cambia.
- `PlaybackService.kt`: reproducción en segundo plano, notificación y pantalla de bloqueo (Media3).
- `PlayerSheet.kt` y `Screens.kt`: pantallas (Jetpack Compose).

Cada cambio en la rama `nativo` arma el APK en Actions. Se instala como `com.sonodial.player`, aparte de la app web.
Para poder actualizar encima hacen falta los secretos `KEYSTORE_B64`, `KEYSTORE_PASSWORD` y `KEY_ALIAS`.
