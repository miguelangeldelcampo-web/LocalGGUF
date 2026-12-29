# Local GGUF — Android v0.6.1

Chat de texto con modelos de lenguaje GGUF ya descargados en el teléfono. La inferencia se ejecuta en el dispositivo con **llama.cpp b6000**, enlazado mediante JNI; no es un chat de demostración y no utiliza una API remota. No contiene pesos de modelos. La versión 0.6.1 reduce el contexto innecesario, detecta saludos fuera de tema y reintenta una sola vez. La versión 0.6.0 incorpora memoria de sesión reforzada, respuesta adaptativa a batería y estado térmico, saludos festivos personalizados y degradado de 0% a 90% de transparencia. Conserva la corrección de Gemma y protección antirrepetición de v0.5.0, los colores Minimo Keyboard y el asistente flotante.

## Descargas

- **APK listo para instalar:** [Releases de LocalGGUF](https://github.com/miguelangeldelcampo-web/LocalGGUF/releases).
- **Código fuente:** este repositorio es un proyecto de Android Studio. Descargalo como ZIP desde Code o clonalo con Git.
- Android 8.0/API 26 o superior (ARM64, ARM32 y x86_64). No se incluye ningún modelo GGUF ni material de firma privado.

## Funciones
- Explorador de documentos de Android (SAF), sin permisos de lectura global. Copia el GGUF al directorio privado de la app, verifica su firma y admite GGUF v2/v3 de un solo archivo.
- Lista de modelos importados, cambio de modelo y eliminación de las copias privadas.
- Chat AMOLED en español con streaming UTF-8, cancelación cooperativa y conversación local por modelo (últimos 50 turnos completos como máximo).
- Motor CPU (ARM64, ARM de 32 bits y x86-64), con mmap de pesos.
- Configuración persistente: contexto 512/1024/2048/4096, máximo de respuesta 64–1024 (hasta la mitad del contexto), temperatura 0–2, 1–8 hilos y plantilla de conversación.
- Detección de arquitectura Gemma y plantilla de conversación correcta en modelos Gemma estándar, incluso si una configuración anterior indicaba Llama 2/Mistral. Penalización de repetición y corte de ciclos/control de turnos; protección contra marcadores de rol partidos en varios tokens.
- Formateo según el metadata del modelo; permite elegir manualmente ChatML, Llama 3, Gemma, Phi 3, Llama 2 o Mistral v3.
- Memoria de sesión: se priorizan los turnos recientes completos y se reduce primero la reserva de salida si es necesario. Cuando no caben los turnos antiguos, se intenta incluir extractos textuales de los primeros y más recientes omitidos (según espacio disponible) y no se inventan resúmenes. La ventana de tokens sigue siendo finita; el historial visible no se modifica por este ajuste.
- Sin permiso INTERNET en el manifest. No hay telemetría ni claves API. El selector del sistema puede ofrecer proveedores en línea, pero seleccioná un archivo local para trabajar offline.

## Requisitos de compilación
Instalá Android Studio, JDK 17 (JDK 21 también puede ejecutar Gradle 8.9), Android SDK Platform 35, NDK Side by side **27.2.12479018** y CMake **3.22.1** mediante SDK Manager > SDK Tools > Show Package Details. El wrapper Gradle 8.9 está incluido, con Android Gradle Plugin 8.7.3.

La primera compilación necesita Internet para descargar Gradle, AGP y el código fuente de referencia de llama.cpp b6000 desde GitHub. No se descargan modelos. El APK resultante no necesita conexión. No hace falta instalar una aplicación de servidor o Termux.

### Android Studio (Windows, macOS, Linux)
1. Descomprimí el ZIP y abrí la carpeta `LocalGGUF` en Android Studio.
2. En Settings > Build, Execution, Deployment > Build Tools > Gradle, seleccioná JDK 17 para Gradle.
3. Sincronizá Gradle y completá las instalaciones de SDK/NDK/CMake solicitadas.
4. Build > Build Bundle(s) / APK(s) > Build APK(s), o Run con un dispositivo compatible conectado por USB.
5. El APK debug estará en `app/build/outputs/apk/debug/app-debug.apk`.

### Terminal
macOS/Linux:
```bash
chmod +x gradlew
./gradlew :app:assembleDebug
```
Windows:
```bat
gradlew.bat :app:assembleDebug
```
Si la red corporativa impide la descarga directa de llama.cpp, descargá el archivo de la release b6000 desde el enlace oficial indicado abajo, descomprimilo y pasá la ruta absoluta a su carpeta raíz:
```bash
./gradlew :app:assembleDebug -PllamaSourceDir=/ruta/llama.cpp-b6000
```
En Windows el equivalente es `gradlew.bat :app:assembleDebug "-PllamaSourceDir=C:/ruta/llama.cpp-b6000"`. No cambies el tag sin revisar las API de JNI.

## Asistente de Android
1. En Local GGUF, entrá a Ajustes > Configurar asistente predeterminado.
2. Tocá Abrir configuración y en Android seleccioná Aplicaciones predeterminadas > Aplicación de asistente digital > Local GGUF. En Samsung suele aparecer como Elegir aplicaciones predeterminadas > Aplicación de asistente digital.
3. Si actualizaste desde 0.2.0, volvé a seleccionar Local GGUF (la actividad de asistente cambió). Con un modelo importado, ejecutá el gesto de asistencia de tu teléfono (dependiendo del fabricante y método de navegación, puede ser mantener Inicio pulsado o deslizar desde una esquina inferior). Local GGUF abre el chat y enfoca el campo de escritura si el modelo está listo.
4. Podés volver al asistente anterior en la configuración del sistema.

La Activity independiente `AssistActivity` declara `android.intent.action.ASSIST` y la categoría DEFAULT. Al invocarla se muestra solamente un compositor de texto en una ventana translúcida sin oscurecer la app anterior. Tocá el input para abrir el teclado. Enviar o Enter oculta el teclado y expande el panel en aproximadamente 280 ms hasta un tercio de la altura útil. Tocá fuera o la cruz para cerrarlo. No requiere permiso de superposición. El degradado llega a 90% de transparencia arriba y 0% abajo (opacidad entre 10% y 100%). La conversación flotante se conserva en RAM aunque cierres y vuelvas a invocar el asistente, hasta iniciar un nuevo chat con +, cambiar de modelo o finalizar el proceso de la aplicación. No modifica el historial del chat normal ni se guarda en disco. Se conservan hasta 50 pares completos. El motor nativo se comparte y las cancelaciones son independientes. El asistente acepta texto, no escucha el micrófono, no implementa VoiceInteractionService, hotword ni acceso al contenido visible de otras apps. Ignora explícitamente datos extra enviados por Android con la invocación. El sistema y el fabricante deciden qué gesto o botón está disponible.

## Primer chat
1. Conseguí un modelo de texto **Instruct/Chat** ya convertido a GGUF, de un solo archivo, compatible con llama.cpp b6000. No uses un modelo de embeddings, un proyector multimodal (mmproj), GGML antiguo ni un archivo Safetensors.
2. Copialo a Descargas del teléfono.
3. Tocá Importar GGUF y elegí el archivo. Esperá a que diga "Modelo listo". Se conserva una copia privada; el original no se modifica.
4. Escribí una pregunta, tocá Enviar. Detener interrumpe la generación (puede tardar durante una operación nativa).
5. Probá un seguimiento: "Me llamo Alex", y luego "¿Cómo me llamo?". Verificá que recuerde el turno previo.
6. En Ajustes podés reducir contexto e hilos si el dispositivo es lento.

## Contexto permanente y adaptativo (v0.6.0)
En Ajustes, ingresá tu nombre (opcional, hasta 60 caracteres) y tu contexto personal (opcional, hasta 600). Se guardan localmente. El contexto permanente acompaña las consultas en modo Inteligente y Completo; el nombre se incluye cuando es pertinente en modo Inteligente. En Directo no se envían estos datos al modelo. La app incluye fecha, día, hora, zona y offset horario locales; nivel, temperatura de batería reportada por Android en °C y estado de carga; RAM usada estimada/total/disponible; modo ahorro de energía; fabricante/modelo, versión de Android, idioma y nombre/código del color seleccionado. Cuando algún dato no esté disponible, se indica sin inventar valores. No se consulta ubicación, IMEI, aplicaciones abiertas ni Internet. Los datos se capturan al enviar la pregunta, no en tiempo real durante la respuesta; no se guardan como mensajes del historial (el modelo podría mencionarlos en su propia respuesta). En modo Inteligente se seleccionan solo los datos actuales pertinentes a la pregunta; en Completo se incluyen todos. La aplicación agrega los datos al último turno de usuario para respetar modelos como Gemma que no admiten un rol system separado. La respuesta sigue dependiendo de la capacidad del modelo; no todos los modelos pequeños interpretan los datos correctamente.

Gemma 3 IT: la configuración existente de plantilla vuelve a Automática una sola vez al actualizar a v0.5.0 (los demás ajustes e historial se conservan). Se recomienda un chat nuevo si había repeticiones. Los turnos antiguos que contienen marcadores internos se excluyen del contexto sin borrarse del historial. El guardado de ajustes no requiere conexión. Si el perfil y la consulta son extensos, aumentá el contexto a 1024 o 2048 tokens; el motor ajusta el máximo de respuesta cuando la ventana es limitada.

### Respuestas adaptativas
El motor utiliza los datos actuales y mantiene la conversación en cada respuesta. Se agregan instrucciones de brevedad y límites efectivos de generación, sin modificar las preferencias guardadas:
- Normal: respeta los tokens e hilos configurados.
- Modo breve: batería ≤20%, batería a partir de 40 °C, ahorro de energía activo o estado térmico de Android moderado. Máximo 96 tokens, hasta 2 hilos.
- Modo muy breve: batería ≤10%, batería a partir de 45 °C o estado térmico de Android severo o superior. Máximo 48 tokens, hasta 2 hilos.
- Se aplica siempre el menor límite configurado. Los datos no disponibles no activan una condición por sí solos. El estado térmico se consulta en Android 10 o superior. Estas son políticas de generación locales, no umbrales de seguridad del hardware; no se ha medido el ahorro energético.
- Saludo automático de Navidad (24 y 25 de diciembre) y Año Nuevo (1 de enero), con el nombre configurado si existe. Se agrega una vez por fecha y sesión a la primera respuesta no vacía, sin depender de que el modelo interprete correctamente el calendario. En el chat principal se recuerda la fecha junto al historial; en el asistente se recuerda en memoria. El botón Nuevo chat reinicia el saludo y la conversación.
- Los datos pertinentes del dispositivo se capturan en cada solicitud; no se guardan como un turno extra. Los límites y saludos se aplican a nivel de aplicación y también funcionan en modo Directo.

## Configuración inicial recomendada
En equipos de poca memoria: Gemma 3 270M IT Q4_K_M (muy compacto, capacidad conversacional limitada), Qwen2.5 0.5B Instruct Q4_K_M o SmolLM2 360M Instruct Q4_K_M, contexto 512–1024, salida 64–128, 2–4 hilos, temperatura 0.7. Gemma 3 270M IT Q4_K_M se probó con el puente JNI del proyecto en escritorio; los demás son sugerencias de modelos/ajustes. El tamaño de archivo no equivale a RAM requerida: además de pesos, hay memoria intermedia, caché y sistema. Un modelo de 7B puede no caber o resultar muy lento. Revisá también la licencia del modelo concreto que descargues.

Requisitos de ejecución: Android 8.0/API 26 o superior, ABI arm64-v8a, armeabi-v7a o x86_64. La variante ARM de 32 bits se compiló pero todavía no se probó en el dispositivo: usá modelos muy pequeños por los límites de memoria y de direccionamiento. Para consultar en un dispositivo ADB: `adb shell getprop ro.product.cpu.abilist`.

## Estructura
- `app/src/main/java/ar/com/migue/localgguf/MainActivity.java`: interfaz y controlador de chat.
- `ModelStore.java` / `ModelValidation.java`: copias, tamaño y cabecera.
- `ChatSettings.java`: configuración persistente.
- `NativeEngine.java`: puente JNI.
- `Utf8Stream.java`: respuestas incrementales Unicode.
- `app/src/main/cpp/native_chat.cpp`: carga real del modelo, tokenización, plantillas, prefill, sampling, decodificación y cancelación.
- `app/src/main/cpp/CMakeLists.txt`: dependencia fijada y configuración de CPU.
- `DeviceContext.java` / `PromptContext.java`: captura local y composición de contexto.
- `ResponsePolicy.java`: límites de generación por energía/temperatura y saludo por día.
- `FloatingSession.java`: contexto de sesión flotante en RAM, independiente del chat principal.
- `session_context.h` / `tests/SessionContextTest.cpp`: selección de historial y extractos ajustados al presupuesto de tokens.
- `generation_guard.h` / `tests/GenerationGuardTest.cpp`: protección y pruebas de regresión.
- `tests/LogicTest.java`: pruebas aisladas de lógica.

## Estado de validación
- Código Java compilado con ECJ contra las clases de una plataforma Android disponible: correcto.
- Recursos XML compilados y enlazados con AAPT2: correcto.
- Puente C++ comprobado con g++ en modo syntax-only contra los headers reales de llama.cpp b6000 y JNI: correcto (log Android simulado únicamente para este chequeo).
- Pruebas de cabecera, nombres, UTF-8 incremental, temas, degradado hasta 90%, RAM, contexto personal, límites de energía y temperatura, fechas festivas y reinicio/persistencia de sesión flotante: correctas.
- Pruebas nativas del ajuste de conversación: retención de turnos recientes, extractos de turnos anteriores, exclusión selectiva de marcadores corruptos, límite de ventana y caracteres UTF-8: correctas.
- Pruebas de regresión para el marcador [INST] partido byte a byte, delimitadores Gemma y patrón de tokens repetido; comprobación del formato Gemma con el motor nativo.
- Motor nativo compilado y enlazado con CMake y NDK r27c para ARM64, ARM32 y x86_64. Java compilado, convertido a DEX y recursos enlazados. APK universal empaquetado, alineado y firmado con una clave de prueba.
- Prueba real de la carga y generación JNI en host Linux con el archivo pequeño de prueba stories260K.gguf (52 bytes de respuesta en esta versión), sin incluir dicho modelo en el APK.
- Pendiente: probar el archivo Gemma 3 270M IT Q4_K_M exacto del usuario en su teléfono, ya que no fue proporcionado. Los sensores reales dependen del dispositivo.
- Pendiente: instalación y prueba visual en un dispositivo Android; transparencia, gesto de asistencia e inferencia en teléfono aún no verificados. No se efectuó una compilación por el wrapper Gradle; el APK se generó con las herramientas oficiales de Android y CMake.

## Limitaciones de la primera versión
- CPU solamente; no hay GPU, Vulkan, imágenes, voz, RAG ni servidor HTTP.
- Solo archivos monolíticos. El motor soporta las arquitecturas de la versión fijada, no todos los GGUF existentes; algunos templates Jinja complejos no están soportados y requieren selección manual compatible.
- El contexto se vuelve a preparar para cada respuesta; aún no se reutiliza la caché KV entre turnos.
- El usuario necesita espacio para la copia adicional del archivo. La validación de cabecera no garantiza que todos los tensores estén íntegros; el motor valida al cargar.
- La aplicación guarda la conversación en preferencias privadas sin cifrado adicional. Desinstalar elimina copias e historial. No hay servicio de inferencia persistente para segundo plano: Android puede detener el proceso.
- Una falta severa de memoria o archivos dañados pueden provocar que el sistema cierre el proceso nativo; probá con modelos pequeños de origen confiable.

## Fuentes y dependencias
- llama.cpp, release b6000, MIT: https://github.com/ggml-org/llama.cpp/tree/b6000
- Código fuente de release: https://github.com/ggml-org/llama.cpp/archive/refs/tags/b6000.tar.gz
- Estado térmico de Android: https://developer.android.com/reference/android/os/PowerManager
- Batería de Android: https://developer.android.com/reference/android/os/BatteryManager
- Documentación Android de llama.cpp: https://github.com/ggml-org/llama.cpp/blob/master/docs/android.md
- Gradle Wrapper 8.9 (scripts y JAR oficiales bajo Apache 2.0): https://github.com/gradle/gradle/tree/v8.9.0
- Android Gradle Plugin 8.7: https://developer.android.com/build/releases/past-releases/agp-8-7-0-release-notes
- Documentación JDK/Android: https://developer.android.com/build/jdks

El código llama.cpp no está incluido en este ZIP: CMake lo descarga al compilar o utiliza una copia local según el parámetro documentado.

## Cambios v0.3.0
- Burbujas con ancho establecido, texto blanco, contraste reforzado, scroll sin solicitar foco, indicador de espera y errores dentro del chat.
- Asistente flotante inicial de 64 dp, expansión animada hasta un tercio de la altura útil y soporte del botón Enviar, acción IME y Enter físico. Ventana translúcida independiente con tarea separada, sin capturar contenido de la app de abajo.
- Una sola cola de inferencia y un modelo nativo compartido entre chat y asistente; cancelación por solicitud.
- El APK se firmó con la misma clave de prueba que v0.2.0. En un dispositivo que tenga esa versión, la actualización no debería requerir desinstalación.


## Cambios v0.4.0
- Selector persistente de apariencia en Ajustes. Se recuperaron las 16 paletas reales del código de Minimo Keyboard v1.66 (Black AMOLED, Blanco Nube, Amarillo Pastel, Azul Cielo, Rosa Bubblegum, Rosa Waifu, E.V.A., Nezuko, Pumpkin, Gray Nardo, Verde Aceituna, Verde Gameboy, XMAS, Rojo Ferrari, Transparente y Gradiente). Además se conserva Local GGUF AMOLED como valor predeterminado. Los colores base, activos y de enviar vienen de Minimo; el contraste de los textos se adapta a la interfaz de chat.
- En el asistente expandido el fondo reemplaza el rectángulo opaco por un degradado de alfa 0 arriba a alfa 255 abajo, con el color de la paleta seleccionada. Texto con halo de contraste, compositor sólido, contenido de la app anterior visible. El tema Transparente se adapta a una base sólida como solicita el usuario; la app principal no se vuelve translúcida.
- RAM total, utilizada de forma estimada (total menos disponible) y disponible en Ajustes; resumen y barra actualizados cada 2 segundos en la pantalla principal, porcentaje en el asistente expandido. No agrega tráfico de red ni permisos de Internet. Android considera también páginas recuperables en su estimación de memoria disponible.
- Versión visible en el encabezado y Ajustes; versionName 0.4.0, versionCode 4. La actualización usa la misma firma de v0.3.0.
- Pruebas automatizadas: contraste de las 17 paletas, colores Gameboy/Nardo/Ferrari, alfa superior e inferior y cálculo de memoria. No se probó visualmente en un dispositivo Android real.

## Cambios v0.6.1 — Respuestas repetidas
- Contexto Inteligente (predeterminado), Completo y Directo (solo pregunta, sin perfil ni historial de inferencia). El historial visible no se borra al cambiar de modo.
- Si se detecta un saludo genérico improcedente o una respuesta larga idéntica a la de otra pregunta independiente, se realiza un reintento con menos contexto. Si persiste, se informa; no se sustituye por una respuesta inventada. Se omiten del prompt posterior pares claramente incoherentes de pregunta y saludo.
- Prueba real en escritorio con una copia pública de gemma-3-270m-it-q4_k_m.gguf: aritmética, capital, color del cielo (sin contaminación por el tema de interfaz) y porcentaje de batería. El modelo puede equivocarse (por ejemplo, añadió amarillo como posibilidad para el cielo despejado) y no siempre interpreta bien el historial. No se verificó el funcionamiento en un teléfono Android real.
- Versión 0.6.1, código 7. Se mantienen paquete, firma del APK de distribución, ajustes y funciones anteriores.
