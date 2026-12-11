# Cambios

## Consigna 1 — MVVM + Repository
- `data/RobotRepository.kt`: único acceso a Retrofit (flota, operaciones, operador).
- `ui/RobotViewModel.kt`: estado en `StateFlow<RobotUiState>`; carga inicial en `init` (una vez, sobrevive a rotación); `refresh()` manual con guarda anti-reentrada.
- `ui/RobotScreen.kt` y `ui/components/RobotCard.kt`: Composables sin acceso a datos, solo reciben estado y emiten acciones.
- `MainActivity.kt`: solo compone dependencias y recolecta el estado con `collectAsStateWithLifecycle`.
- Mock y `mock_config.json` sin cambios. Room, filtro y validaciones quedan para las consignas 2–4.
