# Cambios

## Consigna 1 — MVVM + Repository
- `data/RobotRepository.kt`: único acceso a Retrofit (flota, operaciones, operador).
- `ui/RobotViewModel.kt`: estado en `StateFlow<RobotUiState>`; carga inicial en `init` (una vez, sobrevive a rotación); `refresh()` manual con guarda anti-reentrada.
- `ui/RobotScreen.kt` y `ui/components/RobotCard.kt`: Composables sin acceso a datos, solo reciben estado y emiten acciones.
- `MainActivity.kt`: solo compone dependencias y recolecta el estado con `collectAsStateWithLifecycle`.
- Mock y `mock_config.json` sin cambios. Room, filtro y validaciones quedan para las consignas 2–4.

## Consigna 2 — Room + manejo de fallos
- `local/RobotDatabase.kt`: DB v2 (migración 1→2) con `sync_meta` (última sync exitosa). `reemplazarFlota` es `@Transaction`: borra, inserta y marca la sync juntos; si falla, rollback.
- `data/RobotRepository.kt`: Room es la fuente observable; `refresh()` solo escribe si el HTTP fue exitoso (lista vacía válida = flota vacía). Un error no toca la base. Errores clasificados (HTTP, timeout, red, datos inválidos).
- `domain/Robot.kt`: modelo de dominio; la UI ya no depende de DTOs.
- `ui/RobotViewModel.kt`: `FleetStatus` = LOADING / EMPTY / ERROR_NO_DATA / ERROR_WITH_DATA / CONTENT, combinando robots + última sync + estado de consulta.
- Persiste ante muerte de proceso aunque la siguiente consulta falle.

## Consigna 3 — Filtro reactivo
- `domain/Robot.kt`: `isCritical` (ERROR o batería < 20), `RobotFilter` y `filterRobots` (filtro + búsqueda, función pura).
- `ui/RobotViewModel.kt`: el filtro vive en el ViewModel (sobrevive a la rotación); `visibleRobots` se recalcula en el `combine` al cambiar filtro, búsqueda o flota en Room.
- UI: `FilterChip` "Todos (n)" / "Críticos (n)", marca "CRÍTICO" en la tarjeta, mensaje cuando el filtro no devuelve robots.

## Consigna 4 — Validación de solicitudes y feedback
- `domain/Operation.kt`: `validateOperation` (IDLE, batería >= 20%, telemetría <= 30 s desde `updatedAt`, sin solicitud en curso) devuelve `Allowed` o `Denied(motivos)`; `OperationOutcome` (Accepted / Rejected / Unknown) y `OperationStatus` por robot.
- `data/RobotRepository.kt`: un único POST sin reintentos; cualquier falla de comunicación = `Unknown` (resultado desconocido, no rechazo).
- `ui/RobotViewModel.kt`: `requestOperation` reserva atómicamente el robot (anti-duplicados), relee el robot desde Room y revalida antes de enviar, aunque el botón no lo haya impedido. Estado por robot en el ViewModel (sobrevive a rotación/segundo plano). Tick de 1 s para que el botón se deshabilite al vencer los 30 s.
- UI: botón habilitado solo si `Allowed`, motivo visible, y textos distintos para en curso / aceptada (sin confirmar ejecución física) / rechazada / desconocida / bloqueada.
- Nada reenvía solicitudes automáticamente (rotación, reinicio, recuperación de red).
