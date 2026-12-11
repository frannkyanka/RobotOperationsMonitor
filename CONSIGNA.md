# Desarrollo de Aplicaciones I — Final práctico


Se permite el uso de inteligencia artificial, asistentes de código y documentación. Se evaluará el comportamiento de la aplicación y su arquitectura.

## Caso

Una organización supervisa robots de servicio mediante Robot Operations Monitor. Se entrega una aplicación base en Kotlin que consulta una representación completa de la flota y permite solicitar operaciones. La misma, tiene deficiencias en su arquitectura, persistencia y tratamiento de resultados. La telemetría y las operaciones utilizan Retrofit y un mock HTTP en proceso. No hay robots reales. La consulta de operador utiliza un GET público por HTTPS o un GET mock equivalente, según el JSON de configuración; ambos son consultas auxiliares de datos ficticios, no autentican operadores. Los escenarios se seleccionan externamente, sin controles en la interfaz. La práctica se puede completar sin conexión utilizando el mock.

### 1. Refactorización arquitectónica

Implementar MVVM y Repository. La UI debe representar un estado observable y comunicar acciones, no debe acceder directamente a Retrofit, Room ni ejecutar operaciones de persistencia. Exponer el estado mediante StateFlow y recolectarlo de forma compatible con el ciclo de vida. Mantener la consulta manual y la carga inicial controlada, sin consultas reiteradas como efecto de una recomposición. Conservar el mecanismo de configuración externa del mock y la consulta auxiliar de operador, trasladando también su acceso a datos fuera de Compose. No se exige incorporar controles de escenarios a la interfaz. No se exige persistir el directorio ni que el GET público funcione cuando la red no está disponible.

### 2. Persistencia local y manejo de fallos

Utilizar Room como fuente local observable de la flota. El proyecto ya contiene la entidad, el DAO y la clase de base de datos iniciales. Integrarlos y modificar lo necesario. Cada consulta HTTP exitosa devuelve una representación completa, por lo que una lista vacía válida implica una flota vacía. Los cambios del reemplazo deben ser atómicos. Un error de comunicación no debe eliminar la última información válida. Distinguir carga inicial, flota vacía confirmada, error sin datos y error con datos almacenados. Conservar los datos ante muerte del proceso y reapertura, incluso si la siguiente consulta falla.

### 3. Filtro reactivo

Agregar un control para alternar entre todos los robots y aquellos en condición crítica (estado ERROR **o** batería estrictamente inferior al 20%). El resultado debe actualizarse al cambiar el filtro y al cambiar la información de la flota. Conservar el filtro ante cambios de configuración (rotación). Mantener la búsqueda por nombre o ID si se conserva en el proyecto; la prueba del filtro se realiza con búsqueda vacía. La UI debe mostrar el estado y la batería de los robots.

### 4. Validación de solicitudes y feedback

Una nueva solicitud solo puede iniciarse cuando se cumplen simultáneamente estas cuatro condiciones:

- Estado IDLE.
- Batería mayor o igual a 20%.
- Antigüedad de telemetría no mayor a 30 segundos, calculada desde `updatedAt`.
- Ninguna solicitud en curso para ese robot.

La validación debe existir también fuera del botón, al procesar la acción. Evitar solicitudes duplicadas mientras una anterior está en curso. Mostrar el motivo cuando no se permita solicitar. Distinguir solicitud en curso, aceptada, rechazada explícitamente y resultado desconocido por falla de comunicación. La aceptación no demuestra ejecución física. No reenviar automáticamente solicitudes operativas pendientes o desconocidas al rotar, reiniciar o recuperar la comunicación. Los resultados deben seguir disponibles al regresar de segundo plano si el ViewModel permanece vivo.

No se exige persistir solicitudes operativas a través de la muerte del proceso, realizar una parada de emergencia ni implementar validaciones del lado de un servidor: el mock es exclusivamente una herramienta de evaluación.

## Entrega

Entregar el código fuente completo con sus scripts de build. Demostrar el comportamiento con los escenarios JSON suministrados (ver README). Se permite seleccionar escenarios y modificar los datos de prueba. 
No alterar el mecanismo del mock para simular una solución. No se considerará suficiente una interfaz que solamente aparente funcionar mediante datos fijos o estados visuales sin implementación efectiva. En la defensa, si una funcionalidad no fue implementada, declarar la limitación y resolver el escenario teórico planteado.
