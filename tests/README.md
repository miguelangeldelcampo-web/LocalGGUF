# Pruebas locales y manuales

Con JDK 17 instalado, desde la raíz del proyecto:

```bash
mkdir -p test-classes
javac -encoding UTF-8 -d test-classes app/src/main/java/ar/com/migue/localgguf/{ModelValidation,Utf8Stream,UiPalette,RamSnapshot,PromptContext,ResponsePolicy,FloatingSession,ReplyQuality}.java tests/LogicTest.java
java -cp test-classes ar.com.migue.localgguf.LogicTest
```

## Pruebas manuales pendientes en Android
1. Importación: elegir un pequeño GGUF Instruct válido y verificar nombre/tamaño y estado listo.
2. Archivo inválido: elegir un .txt; esperar rechazo y conservación del modelo anterior.
3. Chat: preguntar en español y comprobar streaming, acentos, respuesta completa y selección de texto.
4. Seguimiento: confirmar memoria de lo conversado y persistencia al cerrar/reabrir.
5. Cancelación: detener una respuesta larga y enviar otra.
6. Ventana: elegir 512 y pedir un mensaje largo; verificar recorte de turnos o error explícito.
7. Dos modelos: alternar y verificar carga, conversaciones separadas y eliminación de copias.
8. Modo avión: repetir el chat con un modelo ya importado.
9. Memoria: verificar que un modelo grande se rechace o falle de manera comprensible; ajustar contexto/hilos.
10. Confirmar arm64 en un equipo real y x86_64 en emulador.

## Asistente digital (v0.2.0)
- Verificación estática completada: el manifest empaquetado incluye ACTION_ASSIST y CATEGORY_DEFAULT; SDK mínimo 26; contiene bibliotecas JNI ARM64, ARM32 y x86_64. Firma APK v2/v3 y alineación de 16 KiB verificadas.
- En un dispositivo real: instalar el APK, importar el GGUF, abrir Ajustes > Configurar asistente predeterminado, seleccionar Local GGUF en Android, invocar el gesto de asistencia, enviar una consulta y volver a la aplicación anterior. Comprobar que el campo tenga foco y que el asistente no necesite Internet.
- En equipos con Android de 32 bits, verificar primero un modelo pequeño (por ejemplo 360M), ya que el espacio de memoria virtual es limitado.

## Verificación v0.3.0
- Ejecutada: prueba real de JNI en host Linux con stories260K.gguf obtenido del repositorio público de pruebas ggml-org/models, plantilla ChatML solo a efectos de probar tokenización, 32 tokens. El motor cargó el modelo y devolvió 53 bytes por callback, estado=0. Este modelo base no es una recomendación para conversar y no se redistribuye.
- Ejecutada: ECJ, D8, AAPT2 y pruebas lógicas.
- Pendiente en teléfono: actualización sobre versión 0.2 sin borrar modelos; seleccionar de nuevo Local GGUF como asistente. Desde otra app, verificar el fondo visible sin dim, solo barra inicial, tap para teclado, botón enviar/Enter, animación y altura aproximada de 1/3. Validar texto legible, desplazamiento con respuesta larga, cancelar, cerrar tocando fuera y cambiar de modelo. Verificar falta de modelo y plantilla incompatible con aviso explícito.

## Verificación v0.4.0
- Prueba LogicTest: 17 paletas sin claves duplicadas, contraste de los textos sobre fondos sólidos >= 4.5:1, valores originales Gameboy/Nardo/Ferrari, gradiente de alfa creciente 0→255 y cálculo de RAM con límites.
- Prueba manual pendiente: cambiar cada tema desde Ajustes y guardar; verificar pantalla completa, entrada, respuesta y legibilidad del texto flotante sobre apps claras/oscuras. Ir a Ajustes y regresar; confirmar que se conserva el tema. Comparar cifras RAM con Android (son estimadas), y verificar v0.4.0 en encabezado y ajustes.

## Verificación v0.6.1
- LogicTest incluye selección de datos por tema, respuestas repetidas, modo Directo y exclusión de pares incoherentes.
- GemmaRegression.java ejecuta el motor JNI real en escritorio con la ruta de una copia local de gemma-3-270m-it-q4_k_m.gguf. Compilá las clases Java del motor y la biblioteca JNI para escritorio, y ejecutá con java.library.path apuntando a esa biblioteca. No se incluye el GGUF en el proyecto.
- Verificación manual: responder «hola», preguntar «¿Cuánto es 2+2?», «¿Cuál es la capital de Francia?» y «¿Cuánta batería me queda?». Confirmar respuestas diferentes en chat y asistente flotante. Probar un seguimiento, el modo Completo y Directo, y cancelar mientras se reformula.

## v0.7.0 — Launcher
Prueba aislada (JDK 17):

```bash
mkdir -p test-classes
javac -encoding UTF-8 -d test-classes app/src/main/java/ar/com/migue/localgguf/AppSearch.java tests/AppSearchTest.java
java -cp test-classes ar.com.migue.localgguf.AppSearchTest
```

Pruebas manuales Android 8–15: instalar la variante independiente sin quitar v0.6.1; elegirla como aplicación de inicio, pulsar Home, buscar una app sin modelo, comprobar mayúsculas/acentos, coincidencias ambiguas, selección de apps con nombres duplicados, Enter físico y del IME, botón Abrir, /chat, nueva instalación/desinstalación de apps, retorno con Home y cambio al launcher anterior. Validar ambos indicadores con poco almacenamiento y tras cerrar/reabrir. Invocar el asistente flotante y comprobar apertura sin expansión de respuesta; el chat normal conserva su funcionamiento.

## v0.8.0
Prueba de ranking y transparencia (JDK 17):
```bash
javac -encoding UTF-8 -d test-classes app/src/main/java/ar/com/migue/localgguf/{AppSearch,FrequentApps,UiPalette}.java tests/LauncherFeaturesTest.java
java -cp test-classes ar.com.migue.localgguf.LauncherFeaturesTest
```
Prueba aislada del ciclo de vida del motor (actualizada en v0.12.0), usando dobles test-only del puente JNI y reloj monotónico:
```bash
mkdir -p runtime-test-classes
javac -encoding UTF-8 -d runtime-test-classes app/src/main/java/ar/com/migue/localgguf/{ModelRuntime,ModelResidencyPolicy}.java $(find tests/runtime-stub -name '*.java')
java -cp runtime-test-classes ar.com.migue.localgguf.LazyRuntimeTest
```
No debe compilarse el stub con las clases de producción. Verificaciones en teléfono: 1) primera apertura sin GGUF cargado y búsqueda de apps; 2) permitir o no estadísticas y comprobar ranking, abrir app y repetir; 3) añadir reloj u otro widget nativo, volver de su configuración, rotar, reiniciar, redimensionar, remover; 4) enviar consulta real y esperar el plazo de inactividad configurado, comprobar menor uso de RAM y reconsulta; 5) abrir ↗, revisar freeform soportado o ventana desplazable, teclear, ejecutar app, regresar; 6) seleccionar otro launcher, volver al original y verificar asistente de 1/3.


### PinnedGeometryTest (v0.10.1)
Prueba Java independiente de Android: compilar PinnedGeometry.java y PinnedGeometryTest.java y ejecutar ar.com.migue.localgguf.PinnedGeometryTest. Verifica el widget anclado arriba y antes de la respuesta, los límites de la zona de respuesta, el modo sin widget, los tamaños grandes y el espacio reducido por teclado, más 20.000 combinaciones deterministas de dimensiones.


### TickerTest (v0.11.0)
Compilar TickerText.java y TickerTest.java, ejecutar ar.com.migue.localgguf.TickerTest. Comprueba texto normalizado y acotado, títulos repetidos, muestra genérica sin previews, separación por paquete, orden/deduplicación, límite del feed y geometría del desplazamiento positivo de izquierda a derecha y su bucle.

## v0.12.0 — Gestión de memoria

Prueba de límites del temporizador:

```bash
javac -encoding UTF-8 -d test-classes app/src/main/java/ar/com/migue/localgguf/ModelResidencyPolicy.java tests/ModelResidencyPolicyTest.java
java -cp test-classes ar.com.migue.localgguf.ModelResidencyPolicyTest
```

Pruebas físicas pendientes: importar Gemma, configurar 1 minuto, consultar, esperar y volver a consultar; comprobar que la conversación y el modelo siguen disponibles. Configurar 120 minutos, dejar el teléfono conectado al cargador durante 10 minutos y comprobar que libera el modelo al terminar cualquier consulta; desconectar/reconectar antes del límite y comprobar que reinicia la cuenta. Abrir otras apps y verificar que no se carga el GGUF si no se consulta. Repetir desde el asistente y comprobar el comportamiento al apagar la pantalla. El reloj de las pruebas JVM simula el transcurso del tiempo sin esperar minutos reales.

## v0.13.0 — Indicadores, gestos y desenfoque

Prueba aislada:
```bash
javac -encoding UTF-8 -d test-classes app/src/main/java/ar/com/migue/localgguf/GesturePolicy.java tests/GesturePolicyTest.java
java -cp test-classes ar.com.migue.localgguf.GesturePolicyTest
```
`LazyRuntimeTest` verifica también M cargado/descargado. Las pruebas físicas pendientes incluyen: abrir/cerrar las propiedades de distintas apps mediante gesto, navegar listas verticalmente y usar pulsación larga; arrastrar el rasgado a ambos lados y confirmar reapertura, cancelación, imagen personalizada y restauración; confirmar que la temperatura corresponde a la batería y que M cambia al terminar carga/descarga; invocar el asistente en Android 11 (atenuación) y Android 12+ (blur soportado y desactivado durante ahorro de energía), verificar la animación inicial y el teclado, regresar con Atrás.

## v0.14.0 — Rasgado localizado y reparación automática

Pruebas puras de geometría, dirección y tiempo:
```bash
mkdir -p test-classes
javac -encoding UTF-8 -d test-classes app/src/main/java/ar/com/migue/localgguf/{GesturePolicy,TearGeometry}.java tests/{GesturePolicyTest,TearGeometryTest}.java
java -cp test-classes ar.com.migue.localgguf.GesturePolicyTest
java -cp test-classes ar.com.migue.localgguf.TearGeometryTest
```

Prueba aislada del caché (los dobles no se incluyen en el APK):
```bash
mkdir -p cache-tests
javac -encoding UTF-8 -d cache-tests app/src/main/java/ar/com/migue/localgguf/TearImageCache.java $(find tests/tear-cache-stub -name '*.java')
java -cp cache-tests ar.com.migue.localgguf.TearImageCacheTest
```

Verificación automatizada: 35.000 estados de arrastre, ambas direcciones, punto inicial y punta exactos, límites, bordes ordenados, área monótona y proporcional al progreso efectivo, irregularidades deterministas, cierre de 300 ms, y reutilización del bitmap en 500 peticiones. Verificación manual aún necesaria en dispositivo: probar con foto personalizada, gesto desde puntos diferentes, alternar horizontal/vertical, invertir sentido, soltar corto/largo, observar sombras y fluidez a 60 Hz, navegar y restaurar tras reparación. La temporización lógica es 300 ms; el último frame está sujeto a la frecuencia de refresco del dispositivo.

## v0.15.0 — Material con pliegues y profundidad

```bash
mkdir -p test-classes
javac -encoding UTF-8 -d test-classes app/src/main/java/ar/com/migue/localgguf/{TearGeometry,TearMaterialGeometry}.java tests/{TearGeometryTest,TearMaterialGeometryTest}.java
java -cp test-classes ar.com.migue.localgguf.TearGeometryTest
java -cp test-classes ar.com.migue.localgguf.TearMaterialGeometryTest
```

La prueba modela 35.000 estados de abertura y 12.000 estados de material: mallas, coordenadas de textura, límite interior/exterior, anclaje de extremos, transición de alpha, reutilización de buffers y amortiguación a 300 ms. La revisión visual se hizo con una composición de las mallas exportadas a escritorio, no una captura Android. Falta verificar rendimiento/render real en dispositivos: Android 11 con GPU, versiones antiguas con bandas, widget con bitmap hardware (fallback), y recorridos con imagen personalizada y modelo cargado.

## v0.16.0 — Tela negra fotográfica
Se mantienen las pruebas de geometría, gesto y reparación. TearMaterialGeometryTest comprueba también que las UV del atlas fotográfico son coherentes, que la tira cruza de manera continua el borde, que no hay extremos flotantes ni opacidad residual. Verificar en el teléfono el aspecto de la tela, la sombra, la foto posterior y el desempeño en GPU real.

## v0.17.0 — Curvas orgánicas y profundidad creciente

TearGeometryTest conserva los 35.000 estados de arrastre y valida además la separación media creciente, la apertura notablemente más ancha al final de un gesto largo, y múltiples ondulaciones amplias en ambos labios. Se conserva la prueba de cierre de 300 ms, trayectoria y simetría, límites y ausencia de cruces. Se verificaron visualmente cinco posiciones de apertura mediante una representación de la silueta geométrica exportada a escritorio. TearMaterialGeometryTest mantiene las 12.000 verificaciones de material. La representación no es una captura del renderizador Android ni acredita FPS en hardware real.

## v0.17.1 — Vencimiento absoluto del modelo

LazyRuntimeTest verifica específicamente un plazo de 5 minutos, avance del reloj elapsedRealtime sin ejecutar el temporizador relativo, inspecciones del indicador antes y después del vencimiento, plazo intacto por las inspecciones, descarga exitosa, ausencia de falso M— si falla el JNI, reintento de liberación, archivo GGUF intacto y recarga automática. Prueba física pendiente: consultar con el modelo, inspeccionar el contador, esperar 5 minutos con pantalla encendida y otra vez con pantalla apagada; comprobar M— al volver a ejecutar la app, conservar conversación y enviar otra consulta. La alarma no despertadora es de respaldo y Android puede diferirla.

## v0.18.0 — menú flotante, ocultas y memoria

AppMenuTest valida filtrado/restauración por paquete, exclusión de autocompletado y ranking, diez apps ordenadas, tres celdas iniciales, 10.000 posiciones de panel acotadas, y desenfoque local del búfer. GesturePolicyTest prueba deslizamientos a ambos lados y prioridad vertical/tap. TearGeometryTest y TearMaterialGeometryTest verifican apertura no lineal y cierre de 650 ms. LazyRuntimeTest comprueba además liberación manual, motivo, archivo intacto, indicador y recarga. Las pruebas JVM no sustituyen la validación física de ventanas PixelCopy, vibración o GPU.
