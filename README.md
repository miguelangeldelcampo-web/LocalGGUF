# Local GGUF — Android v0.18.0

Chat de texto con modelos de lenguaje GGUF ya descargados en el teléfono. La inferencia se ejecuta en el dispositivo con **llama.cpp b6000**, enlazado mediante JNI; no es un chat de demostración y no utiliza una API remota. No contiene pesos de modelos. La versión 0.11.1 elimina el título y compacta el encabezado en una sola fila con las notificaciones y el menú de tres puntos verticales. La versión 0.11.0 incorpora un ticker local de notificaciones activas sobre el widget. La versión 0.10.1 corrige el orden vertical: widget fijado arriba, centrado horizontalmente, y respuesta en zona independiente debajo. La versión 0.10.0 fija la respuesta y el widget en regiones independientes, centra los widgets, mueve los accesos de aplicaciones junto al prompt y redondea los menús. La versión 0.9.0 simplifica la interfaz, agrega apertura flotante por pulsación prolongada y establece un fondo degradado de 0% de transparencia abajo a 80% arriba. La versión 0.8.0 añade accesos frecuentes, widgets nativos, carga diferida, superficies translúcidas y modo ventana. La versión 0.7.0 añade el modo launcher de Android, búsqueda y apertura local de apps instaladas y RAM/almacenamiento disponible junto al prompt. La versión 0.6.1 reduce el contexto innecesario, detecta saludos fuera de tema y reintenta una sola vez. La versión 0.6.0 incorpora memoria de sesión reforzada, respuesta adaptativa a batería y estado térmico, saludos festivos personalizados y degradado de 0% a 90% de transparencia. Conserva la corrección de Gemma y protección antirrepetición de v0.5.0, los colores Minimo Keyboard y el asistente flotante.

## Menú glass, aplicaciones ocultas y liberación de RAM v0.18.0

- Menú de apps compacto y flotante, anclado sobre el botón inferior de tres puntos. Panel de vidrio translúcido y redondeado con desenfoque de una copia de baja resolución de la propia ventana (PixelCopy, Android 8+); si no está disponible, se mantiene el panel translúcido. No se captura el contenido de otras aplicaciones. Desenfoque asíncrono y limitado a 144 × 216 píxeles.
- Tocar una aplicación del listado general la abre, pulsación larga solicita ventana flotante, deslizamiento hacia la izquierda abre su información en Android, y hacia la derecha la oculta del launcher. Pulso háptico al abrir y al alcanzar el umbral de gesto, respetando la configuración del sistema. Desplazamiento vertical nativo.
- Ocultar es una preferencia local por paquete: no desinstala ni inhabilita la app. Se excluye del menú, autocompletado y lista de frecuentes. Desde Ajustes → Aplicaciones ocultas, tocar o deslizar a la derecha restaura su visibilidad. En el selector de coincidencias se conserva el comportamiento de autocompletado.
- Hasta diez accesos por frecuencia de uso, ordenados por el criterio disponible (tiempo de uso con permiso de Android o aperturas desde el launcher). Las tres primeras posiciones quedan visibles y el resto se recorre horizontalmente. Se mantienen nombres sin iconos: en esta banda el gesto horizontal desplaza los accesos; las acciones de ocultar/información quedan en el menú de aplicaciones.
- Rasgado con apertura de altura no lineal, ondas asimétricas y separación creciente al avanzar el dedo. Cierre suavizado de 650 ms, sin cambiar los recursos de tela ni la imagen configurable.
- Ajustes avanzados → Memoria del modelo → Liberar modelo de RAM. Encola `NativeEngine.unload()` detrás de cualquier consulta activa y nunca elimina el archivo GGUF, la selección ni la conversación. La siguiente consulta carga automáticamente el modelo seleccionado. Conserva la liberación automática por inactividad/carga, el indicador M/M— y los reintentos si falla el JNI.
- Mismo identificador y certificado que v0.17.1; versionCode 22. Pruebas de lógica, geometría, desenfoque en memoria y descarga manual en JVM verificadas; apariencia real del menú, haptics y rendimiento GPU pendientes en un dispositivo.

## Descarga automática del GGUF v0.17.1

- El vencimiento se guarda como plazo absoluto de `SystemClock.elapsedRealtime()`, incluyendo el tiempo en suspensión, y se programa en el trabajador serial. Una alarma Android no despertadora de respaldo, eventos de encendido/desbloqueo de pantalla, reanudación de la actividad y comprobación periódica del indicador de recursos vuelven a evaluar el vencimiento. No se solicitan permisos adicionales ni se mantiene despierto el teléfono.
- El contador comienza al finalizar la respuesta, incluyendo posibles reintentos. Buscar/abrir apps, leer las métricas o volver a la pantalla principal no reinicia el plazo. La consulta siguiente vuelve a cargar el último GGUF seleccionado. Se mantiene la regla de 10 minutos conectado al cargador.
- Ajustes avanzados muestra el tiempo restante o el motivo de liberación; M— se presenta únicamente tras liberar el modelo nativo correctamente. Si la operación falla se mantiene M y se reintenta en 5 s. Se registra la programación y liberación en Logcat, sin contenidos del chat.
- En suspensión profunda Android puede aplazar toda ejecución; la descarga sucede en la primera oportunidad disponible. RAM libre es un valor global y no necesariamente aumenta por el tamaño del archivo mmap: Android conserva páginas de archivos recuperables como caché.
- Mismo ID y certificado que v0.17.0, versionCode 21. Se conserva el efecto de rasgado y el resto de funciones.

## Rasgado orgánico y progresivo v0.17.0

- Los dos labios ahora tienen ondulaciones sinusoidales independientes de escala amplia, combinadas con pequeñas variaciones de la tela. Fases y longitudes de onda quedan ancladas a las coordenadas de inicio del gesto, sin regenerar ruido durante el arrastre.
- La separación media de los bordes aumenta con la distancia recorrida desde el punto de contacto: después de una entrada suave, crecen tanto el largo como la altura de la abertura. El área visible aumenta en ambas direcciones, con geometría normalizada y acotada a la pantalla.
- Se mantiene el material fotográfico mate, el deshilachado, las sombras y la imagen posterior exclusivamente dentro de la abertura. Al liberar el dedo, los labios se acercan y la longitud disminuye suavemente durante 300 ms, restaurando por completo el contenido original.
- Conserva prioridad de scroll vertical, reutilización de buffers, carga bajo demanda del GGUF, configuración y todas las otras funciones. Mismo ID y certificado; versionCode 20. Verificación de geometría automatizada y visualización de la silueta en escritorio. Apariencia completa y rendimiento GPU pendientes de prueba física.

## Rasgado de tela v0.16.0

- El nuevo material se basa directamente en la foto de tela negra de referencia. A partir de ella se obtienen una textura de tejido intacto y dos pequeñas tiras de borde deshilachado. No se utiliza una imagen de un agujero fijo.
- La abertura se construye en tiempo real desde el primer punto del dedo hasta su posición actual; los labios son asimétricos y de perfil orgánico. La textura negra mate y los filamentos finos sustituyen el contorno brillante. Un borde superior con sombra profunda, un inferior más suave y una ligera paralaje dan sensación de profundidad.
- La imagen personalizada sigue visible exclusivamente dentro del rasgado. El tejido se mezcla suavemente con la interfaz exterior. La apertura aumenta con el desplazamiento, funciona en ambos sentidos y respeta los gestos verticales. La reparación dura 300 ms lógicos y restaura la interfaz por completo.
- Precarga asíncrona única de la referencia y de la imagen del usuario. Las mallas y sus buffers se reutilizan; no se captura la pantalla ni se decodifican bitmaps durante el gesto. En GPUs sin mallas compatibles se conserva una versión procedural mate.
- Actualización directa sobre v0.13.0 a v0.15.0 con el mismo identificador y certificado. versionCode 19. La clave de firma no se incluye en el proyecto.
- Validación automatizada de geometría y material; falta validar apariencia y fluidez en un teléfono real.

## Rasgado con material deformable v0.15.0

- Los labios del rasgado se modelan como dos superficies trianguladas continuas: el tejido de la interfaz se comprime desde la costura hacia las crestas y se integra con la pantalla intacta. La textura usa únicamente la vista propia del launcher en un buffer RGB565 reutilizable (máx. 600.000 píxeles), sin capturar otras aplicaciones ni guardar imágenes de la pantalla.
- La geometría irregular combina ruido fijo de escala gruesa y fina; los pliegues tienen iluminación direccional, sombras de contacto suaves, espesor fibroso irregular y hebras pequeñas. Las sombras y el grosor quedan dentro de la abertura y la cara plegada fuera. Una ligera paralaje del fondo aumenta la percepción de profundidad.
- Seguimiento inmediato de ambos sentidos, punto inicial exacto, área creciente y prioridad de scroll vertical. La tensión depende de la velocidad del dedo; al soltar, los pliegues recuperan su forma con amortiguación mientras la abertura se repara en 300 ms. El frame final depende del refresco del dispositivo, no de la escala de animaciones de Android.
- Mallas aceleradas en Android 10+ (API 29), con degradación a material procedural/bandas en otros equipos o cuando un widget no se puede pintar en el buffer. No hay captura o decodificación por cuadro: se captura la vista propia una sola vez por gesto y la imagen seleccionada se conserva precargada. No se cambian los widgets, estilos, modelos, búsqueda, notificaciones ni lógica del asistente.
- Instalación: actualización directa sobre v0.13.0 o v0.14.0 de la variante Launcher, mismo identificador `ar.com.migue.localgguf.launcher.v0130`, mismo certificado, versionCode 18. La clave privada permanece fuera del código y del APK.

## Rasgado localizado v0.14.0

- Se reemplaza completamente la antigua cortina vertical. El gesto comienza en las coordenadas del primer toque; puede avanzar en ambas direcciones. Sus dos labios irregulares están anclados al origen y se encuentran en la punta del dedo.
- Una máscara cerrada revela exclusivamente la zona rasgada. El inicio tiene apertura suavizada para evitar una aparición brusca; luego el área geométrica es proporcional al progreso efectivo, limitada al espacio disponible. Los puntos de irregularidad son deterministas y permanecen fijos durante el gesto. Las sombras interiores por capas proporcionan profundidad sin filtros de desenfoque costosos.
- Al soltar o cancelar, reparación automática durante 300 ms medidos con reloj monotónico y frames de Choreographer. No depende de la escala de animación del sistema; la presentación final se produce en el primer frame disponible al alcanzar el plazo. No existe estado de fondo abierto ni requiere otro toque; la interfaz queda intacta.
- La detección concede prioridad al scroll vertical y a las diagonales que no son claramente horizontales. Los controles del pie, el encabezado y los widgets mantienen sus gestos. El área de conversación (o los bordes laterales fuera de encabezado/prompt) inicia el rasgado.
- La imagen seleccionada se precarga en un trabajador independiente; se mantiene una sola copia acotada en memoria y no se decodifica en gestos ni frames. El bitmap se mantiene fijo durante cada rasgado para evitar cambios visibles si una carga asincrónica termina en ese momento.
- Actualización directa de v0.13.0: mismo ID `ar.com.migue.localgguf.launcher.v0130`, misma clave de firma privada y versionCode 17. Conserva GGUF, historial, widgets, permisos y ajustes si la instalación anterior es la variante firmada v0.13.0.

## Interfaz y gestos v0.13.0

- El medidor próximo al prompt refleja el estado real del modelo: **M** cargado; **M—** descargado. Se actualiza cada 2 segundos junto a RAM/disco libres y temperatura de la batería reportada por Android. El detalle también aparece en Ajustes avanzados.
- Deslizá una fila del listado de apps de derecha a izquierda para abrir la ficha de información de esa aplicación en Ajustes del sistema. Se mantienen el toque y la pulsación larga; también se puede deslizar un acceso frecuente o una sugerencia ya seleccionada. El desplazamiento vertical del listado no abre propiedades.
- Deslizá horizontalmente en la zona de conversación de la pantalla principal, o desde los bordes laterales fuera del encabezado y del prompt. Un borde irregular revela el fondo en la dirección del gesto. La versión v0.14.0 reemplaza este comportamiento: la reparación es automática al soltar el dedo, en 300 ms. Los widgets, notificaciones y controles del prompt conservan su navegación habitual.
- Menú ⋮ → **Imagen del rasgado** → Cambiar imagen / Restaurar. Se incluye un paisaje gráfico integrado; la imagen elegida se guarda como una copia privada limitada a 1440 píxeles de lado máximo y se muestra con recorte centrado. No requiere permisos amplios de almacenamiento y no usa Internet.
- Al invocar el asistente, el panel entra con fundido y desplazamiento durante 300 ms. El desenfoque real detrás de la ventana es solicitado al compositor de Android 12+ si el dispositivo lo habilita. Android 8–11 y los equipos/estados sin soporte usan un fondo atenuado translúcido, sin capturar la pantalla.
- La distribución firmada independiente usa el ID estable `ar.com.migue.localgguf.launcher.v0130`; la firma de v0.12.0 ya no estaba disponible. Instalá en paralelo y reimportá el GGUF; los datos de la versión anterior no se trasladan automáticamente. Las versiones futuras de esta variante deben mantener este ID y usar la misma clave y un versionCode creciente. La copia autorizada de firma se entrega por separado y debe permanecer privada; no se incluye en el proyecto ni en repositorios públicos.

## Gestión de memoria v0.12.0

- Ajustes → Memoria del modelo: tiempo de inactividad de 1 a 120 minutos (predeterminado: 5).
- Después de diez minutos consecutivos conectado a cualquier cargador, el modelo se descarga de RAM al quedar inactivo. Desconectar reinicia el contador de carga. Si se consulta tras dicho límite, el modelo se carga para responder y se libera al finalizar.
- La descarga y la inferencia comparten un trabajador serial; una consulta en curso, incluso su reintento, no se interrumpe. El tiempo de inactividad comienza de nuevo al finalizar la consulta.
- El GGUF seleccionado queda guardado; si existe, el último modelo utilizado sirve de respaldo. Ni la descarga ni la búsqueda de apps borran historial o archivos. La siguiente consulta del launcher, asistente o ventana flotante vuelve a cargar automáticamente el GGUF necesario.
- Se usa el reloj monotónico de Android. Si Android congela o suspende el proceso, la liberación puede posponerse hasta que vuelva a ejecutarlo; se verifica de nuevo al volver a la app o antes de inferir. No se usan alarmas exactas, wake locks ni servicios permanentes adicionales.
- El APK independiente v0.12.0 usa `ar.com.migue.localgguf.launcher.v0120` porque no se recuperó la clave privada usada para firmar v0.11.1. Puede coexistir con la instalación anterior; no migra automáticamente modelos, historial, configuración ni widgets. Volvé a importar el GGUF y configurar los roles/accesos de Android. Para compilar con el ID original, no uses `-PstandaloneBuild` y firmá con la clave correspondiente. No se incluye ninguna clave privada.

## Corrección de interfaz v0.11.1

- Se elimina el título visible de la pantalla principal. El ticker usa su espacio en la primera fila, a la izquierda, y el menú de ajustes discretamente a la derecha. Sin avisos queda espacio libre; el widget no cambia de posición por la llegada de avisos.
- El icono de engranaje se reemplaza por tres puntos verticales (⋮), sin borde ni fondo permanente, con respuesta al toque y área táctil de 48 dp. Mantené pulsado ⋮ o Enviar para abrir el chat en ventana flotante.
- La ventana flotante propia tampoco muestra el título; la variante arrastrable conserva un pequeño tirador para moverla, y mantiene su botón de cierre.
- Se conserva la autorización y el funcionamiento del ticker, el widget superior, las respuestas independientes, el prompt, las paletas y la transparencia. APK firmado con el mismo certificado, versionCode 14.

## Novedades v0.11.0 — Ticker de notificaciones

- Se incorpora una única franja semitransparente encima de los widgets (integrada al encabezado desde v0.11.1), con texto de 22 sp, desplazamiento suave de izquierda a derecha y bucle continuo. El movimiento se pausa al tocar un aviso para facilitar la selección.
- Desde **⋮ > Notificaciones > Autorizar acceso**, concedé acceso a notificaciones a Local GGUF en Android. Esta autorización es voluntaria y se puede revocar desde el mismo menú. No se solicita al iniciar la app. La opción **Mostrar ticker** permite desactivarlo sin revocar el permiso. **Mostrar texto de las notificaciones** permite ver solamente el nombre de la aplicación y un aviso genérico.
- Se muestran hasta 32 notificaciones activas del perfil actual, las más recientes primero; se descartan resúmenes de grupo duplicados. Cada aviso muestra un nombre de app y, si se habilitan las vistas previas, un extracto del título y texto. Los avisos marcados como secretos no muestran su contenido. Las restricciones de Android siguen respetándose.
- El carácter `|` separa avisos de distintas aplicaciones; `·` separa avisos consecutivos de la misma app. Un toque abre la aplicación que originó la notificación. Si no tiene una actividad de inicio, se intenta ejecutar su acción estándar de toque. Los avisos se actualizan y retiran al cambiar su estado en Android.
- El banner conserva su espacio cuando está habilitado y autorizado, aunque no haya notificaciones activas, para que el widget no salte cuando llega o se borra un aviso. No dibuja texto si no hay avisos. Fuera de la pantalla principal el ticker no anima ni conserva la lista de avisos.
- Implementación con NotificationListenerService y consentimiento de Android. Solo obtiene una copia temporal de los avisos activos mientras el launcher está visible; los contenidos no se agregan al chat, no se guardan ni se envían a Internet. Se conserva la ausencia del permiso INTERNET. Android puede restringir el acceso en ciertos dispositivos, perfiles o instalaciones.
- APK versión 0.11.0, versionCode 13. Se conservan el identificador y la firma del APK anterior, el widget fijado arriba, la respuesta debajo, el prompt y las funciones anteriores.

## Corrección v0.10.1

- El widget queda **debajo del encabezado y por encima de las respuestas**, centrado horizontalmente. Conserva su tamaño configurado mientras hay espacio suficiente.
- La respuesta ocupa un área fija debajo del widget y se desplaza internamente; no mueve el widget conforme crece el texto. Sin widgets, la conversación utiliza toda el área disponible.
- Se mantienen el prompt, los tres accesos de texto, menús redondeados y transparencia 0%–80%. Si el teclado reduce el espacio, se ajusta u oculta temporalmente el widget para evitar solapamientos.
- APK v0.10.1, versionCode 12, mismo identificador y firma del APK v0.10.0.

## Novedades v0.10.0 (histórico)

- El texto de respuesta ocupa un área fija con desplazamiento interno por encima del widget. El crecimiento del historial o de una respuesta en streaming no mueve el widget, el título ni el prompt. El seguimiento automático continúa mientras se lee el final; al desplazarse hacia arriba se puede leer sin saltos.
- Widgets nativos centrados horizontal y verticalmente en el área útil de la pantalla. Se mantienen las preferencias de altura, los identificadores y el recorrido horizontal entre widgets. Se adaptan a la altura disponible; en una ventana muy pequeña o con el teclado visible, el widget puede reducirse u ocultarse temporalmente para no solapar el texto y el compositor. Sin widgets, la respuesta ocupa toda el área disponible.
- Los tres accesos frecuentes existentes conservan su criterio de ordenamiento, pero muestran solamente el nombre junto al prompt. Una pulsación corta abre la app; una larga solicita su modo ventana. Las sugerencias de búsqueda usan la misma franja para evitar duplicar filas.
- Esquinas de 24 dp en los menús y diálogos propios; esquinas redondeadas en desplegables de configuración. Se adapta el contraste al tema seleccionado. Las pantallas y permisos dibujados por Android o por otras apps conservan su estilo.
- Se conserva el degradado 0% abajo a 80% arriba, las funciones previas, los datos y el motor GGUF bajo demanda. APK v0.10.0, versionCode 11, mismo identificador y certificado de v0.9.0.

## Novedades v0.9.0

- Pantalla limpia: título, engranaje, conversación, widgets únicamente si existen, RAM/disco libre, hasta tres apps frecuentes y compositor. El modelo y la administración se acceden desde **⋮ > Modelos GGUF**, **Nuevo chat**, **Widgets** o **Ajustes avanzados**. El botón ⋯ abre el catálogo de apps. Los avisos solo se muestran cuando aportan información.
- Tocá una sugerencia para completar el nombre; tocá Enviar/Enter para abrir la app. Mantené pulsado el nombre, un acceso frecuente o una entrada del listado para solicitar su ventana libre. Mantené pulsado Enviar con una app coincidente para solicitar lo mismo; si hay varias, seleccioná la app en el diálogo, sin enviar al modelo.
- Mantené pulsado **Local GGUF** o **Enviar** sin app coincidente para abrir la conversación propia en una ventana, conservando el borrador sin enviarlo ni cargar el modelo. Funciona también desde el asistente. El chat flotante conserva su historial independiente.
- Para apps externas se usa la API pública de Android ActivityOptions.setLaunchBounds. Si el dispositivo no anuncia freeform, se ofrece abrir normalmente o cancelar; Android puede ignorar los límites incluso cuando anuncia soporte. No se puede emular una ventana de otra app mediante una superposición propia. Local GGUF sí conserva su alternativa translúcida arrastrable.
- Fondo con alfa 255 abajo (0% de transparencia) y 51 arriba (80% de transparencia) aplicado al launcher, chat flotante y panel del asistente. Los componentes interactivos conservan contraste.
- El APK v0.9.0 (versionCode 10) usa exactamente el paquete y certificado del APK distribuido v0.8.0, por lo que permite instalar encima y conservar los datos de esa versión. No se incluye la clave de firma. Android 8.0 o superior.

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

## Launcher y apertura de aplicaciones (v0.7.0)

1. En Local GGUF, abrí **⋮ > Ajustes avanzados > Launcher de Android > Configurar launcher predeterminado**. Android mostrará el selector de aplicación de inicio. Elegí Local GGUF (o Local GGUF Launcher en la instalación independiente). También es posible hacerlo desde Ajustes del sistema > Aplicaciones predeterminadas > Aplicación de inicio/Pantalla de inicio.
2. En el chat, escribí el comienzo del nombre de una app. La franja sobre el input muestra nombres completos según las aplicaciones visibles e instaladas en el perfil actual. Las búsquedas no distinguen mayúsculas ni acentos.
3. Si hay una coincidencia exacta única, o un prefijo único de al menos dos caracteres, se marca la propuesta «Abrir». Pulsá Enter o Abrir (en el asistente, la flecha) para ejecutarla. Si varias apps coinciden, elegí la correcta; pulsar Elegir/Enter muestra la lista y tocarla completa el nombre. El botón ⋯ muestra el catálogo completo. No se abren aplicaciones por el solo hecho de escribir.
4. Si querés hacer una pregunta que coincide con una app, anteponé `/chat ` al texto. La consulta se envía al modelo sin ese prefijo. Si no hay coincidencia, un texto normal se envía al chat.
5. Las apps pueden abrirse sin cargar ni importar un GGUF, también desde el asistente flotante. No se agregan los lanzamientos a la conversación ni se pasan nombres de apps al modelo. Se consulta exclusivamente ACTION_MAIN + CATEGORY_LAUNCHER y se abren componentes seleccionados por el usuario; no se solicita QUERY_ALL_PACKAGES ni Internet.
6. La burbuja junto al prompt muestra **RAM libre/disponible** según ActivityManager y **Disco libre** según StatFs del volumen interno que contiene los datos de la app. Se actualiza cada 2 segundos mientras la interfaz está visible. El almacenamiento de tarjetas SD externas no se suma. El detalle de RAM utilizada y total se encuentra en Ajustes avanzados.
7. Para volver al launcher anterior, seleccioná otra aplicación de inicio en los ajustes de Android. El asistente digital es una configuración independiente.

## Novedades v0.8.0

### Tres aplicaciones más usadas
La fila del launcher ahora se ubica junto al prompt y muestra hasta tres nombres sin iconos. Tocá ⋮ > Ajustes avanzados > Launcher de Android > Estadísticas de aplicaciones más usadas para conceder voluntariamente el acceso de uso desde Android. Con ese acceso, se ordenan aplicaciones iniciables por tiempo en primer plano en los últimos siete días; si no está concedido o no hay datos disponibles, se cuentan las aperturas realizadas desde Local GGUF. No se inventan aplicaciones frecuentes: si es el primer inicio y no existe historial, la fila permanece oculta. Un toque sobre un acceso abre la aplicación. Los cálculos y datos se quedan en el teléfono; no se pasan al modelo.

### Widgets
En la pantalla completa, debajo de las apps frecuentes, entrás en **⋮ > Widgets > Añadir widget**. Elegí un widget instalado en el perfil actual. Android puede solicitar autorización para vincularlo y la aplicación proveedora puede mostrar su configuración. Los widgets son instancias nativas de AppWidgetHost, no imágenes. Se conservan sus identificadores entre reinicios; deslizando horizontalmente podés recorrer hasta ocho, cambiar la altura o quitar un widget desde ⋮ > Widgets. La configuración de cada widget la controla su propia app. Algunos widgets exigen permisos adicionales, tamaño mínimo o conexión desde la aplicación proveedora; Local GGUF no añade permiso de Internet.

### Carga bajo demanda
Seleccionar un GGUF, iniciar el launcher o buscar/abrir una aplicación ya no carga sus pesos. La primera consulta de IA activa el motor. Se conserva una caché temporal para los seguimientos y se libera según el plazo configurable de inactividad o tras diez minutos de conexión al cargador, sin interrumpir inferencias. Abrir otras apps no fuerza una descarga anticipada. La conversación permanece en su historial. El archivo GGUF permanece guardado. El modelo se valida para inferencia cuando se utiliza, no al simplemente seleccionarlo.

### Semitransparencia y ventana
La pantalla completa aplica un fondo de color semitranslúcido sobre el wallpaper permitido por Android. Los paneles, burbujas, sugerencias y botones usan alfa adaptativo según contraste; algunas paletas o fondos requieren mayor opacidad para conservar legibilidad. Los widgets mantienen sus propios fondos, definidos por sus proveedores. Desde 0.9.0, las vistas usan 0% de transparencia abajo y 80% arriba.

Desde una pulsación larga en ⋮ o Enviar sin app coincidente, ⋮ > Abrir ventana flotante o el icono **Local GGUF Ventana**, abrí una conversación en ventana. Se solicita el modo freeform nativo con límites iniciales cuando el sistema indica soporte; Android y el fabricante pueden ignorar esos límites. Si no hay soporte o se abre a pantalla completa, se usa una actividad translúcida de tamaño acotado sin permiso de superposición: arrastrá el tirador del encabezado para cambiar la posición y pulsá × para cerrar. Esa alternativa no es una superposición permanente ni permite interactuar con toda la app de atrás mientras la ventana está activa. El modo flotante tiene su propio historial persistente, independiente del launcher y del asistente original; ambos comparten el modelo seleccionado y el motor. Los widgets se muestran solo en la pantalla principal.

### Instalación independiente
El APK distribuido v0.8.0 tiene identificador `ar.com.migue.localgguf.launcher.v080` y etiqueta Local GGUF Launcher 0.8. La clave de firma de v0.7.0 ya no estaba disponible en el entorno, por lo que se firmó con otra clave y se eligió instalación paralela para evitar borrar datos anteriores. No actualiza en sitio ni migra modelos/widgets/preferencias de otras versiones. Reimportá el GGUF si lo necesitás. El proyecto mantiene el identificador original como configuración predeterminada; para la variante independiente: `./gradlew :app:assembleDebug -PstandaloneBuild`. Una futura actualización de cualquiera de los paquetes requiere su correspondiente clave de firma. No se incluye ninguna clave privada.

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

La Activity independiente `AssistActivity` declara `android.intent.action.ASSIST` y la categoría DEFAULT. Al invocarla se muestra solamente un compositor de texto en una ventana translúcida sin oscurecer la app anterior. Tocá el input para abrir el teclado. Enviar o Enter oculta el teclado y expande el panel en aproximadamente 280 ms hasta un tercio de la altura útil. Tocá fuera o la cruz para cerrarlo. No requiere permiso de superposición. El degradado llega a 80% de transparencia arriba y 0% abajo (opacidad entre 20% y 100%). La conversación flotante se conserva en RAM aunque cierres y vuelvas a invocar el asistente, hasta iniciar un nuevo chat con +, cambiar de modelo o finalizar el proceso de la aplicación. No modifica el historial del chat normal ni se guarda en disco. Se conservan hasta 50 pares completos. El motor nativo se comparte y las cancelaciones son independientes. El asistente acepta texto, no escucha el micrófono, no implementa VoiceInteractionService, hotword ni acceso al contenido visible de otras apps. Ignora explícitamente datos extra enviados por Android con la invocación. El sistema y el fabricante deciden qué gesto o botón está disponible.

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
- Pruebas de cabecera, nombres, UTF-8 incremental, temas, degradado hasta 80%, RAM, contexto personal, límites de energía y temperatura, fechas festivas y reinicio/persistencia de sesión flotante: correctas.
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
- Prueba real en escritorio con una copia pública de gemma-3-270m-it-q4_k_m.gguf: aritmética, capital, color del cielo (sin contaminación por el tema de interfaz) y porcentaje de batería. El modelo puede equivocarse (por ejemplo, añadió amarillo como posibilidad para el cielo despejado) y no siempre interpreta bien el historial. No se verificó el funcionamiento en el teléfono del usuario.
- Versión 0.6.1, código 7. Se mantienen paquete, firma del APK de distribución, ajustes y funciones anteriores.

## Cambios v0.7.0 — Launcher conversacional
- Rol HOME/DEFAULT y selector del launcher de Android, conservando MAIN/LAUNCHER y ACTION_ASSIST.
- Autocompletado local, selección explícita de coincidencias ambiguas, apertura por botón/Enter, listado de aplicaciones y modo /chat.
- RAM y almacenamiento interno disponibles en una burbuja próxima al prompt, con actualización periódica.
- Se compilaron todas las clases Java y recursos; pruebas lógicas anteriores y de búsqueda de apps superadas, APK v2/v3 y alineación 16 KiB verificados. Se conservaron exactamente las tres bibliotecas JNI del APK v0.6.1, sin modificar el motor. El rol HOME, el teclado, el lanzamiento y la representación visual quedan pendientes de prueba en dispositivo Android real.

## Validación v0.8.0
- Compilación de todas las clases Android, recursos y manifest completada; firma APK v2/v3 y alineación 16 KiB verificadas. Bibliotecas de inferencia ARM64, ARM32 y x86_64 conservadas byte por byte del APK v0.7.0.
- LogicTest, AppSearchTest y LauncherFeaturesTest superados: funciones anteriores, ranking sin fabricar datos, deduplicación, contraste de 17 paletas sobre fondos extremos.
- LazyRuntimeTest con un motor de prueba: no invoca carga al iniciar ni abrir una app, carga en primera consulta, reutiliza caché, descarga por inactividad configurable y por conexión al cargador. El stub solo se compila en pruebas de escritorio y no se empaqueta en la APK.
- Pendientes de verificación física: selección del rol HOME, concesión de acceso de estadísticas, vinculación/configuración de cada widget, comportamiento freeform por fabricante, visibilidad real del wallpaper y movimiento de ventana; no se ejecutó en dispositivo Android real en esta revisión.


## Validación v0.9.0
- Compilación Java y recursos Android completa; LogicTest, AppSearchTest y LauncherFeaturesTest correctos. Verificados los extremos y el orden del degradado para las 17 paletas.
- APK firmado con la misma clave de distribución v0.8.0, firma v2/v3 verificada y librerías ARM64, ARM32 y x86_64 reutilizadas sin cambios.
- Pruebas pendientes en un teléfono: mantener pulsado sugerencia, nombre en el listado y acceso frecuente; mantener pulsado Enviar con un único resultado, con ambigüedad y sin coincidencias; confirmar que una pulsación larga no activa el envío breve; confirmar ventana libre nativa o diálogo de alternativa; conservar borrador, widgets e historial durante la actualización; comprobar visualmente degradado sobre fondos claros y oscuros y modo asistente. El modo freeform depende de Android y del fabricante.


## Validación v0.10.0
- LogicTest, AppSearchTest, LauncherFeaturesTest y PinnedGeometryTest superados. La geometría comprueba que el texto y los widgets nunca se superpongan, incluso en 20.000 combinaciones, y que el widget quede centrado cuando hay espacio suficiente.
- Compiladas las clases Java y los recursos; APK firmado como actualización de v0.9.0 y alineado a 16 KiB. Motor nativo sin cambios.
- Pendiente prueba visual física en Android: desplazamiento durante generación, cambios de teclado y orientación, diferentes proveedores y tamaños de widgets, apariencia de los menús según tema y uso real de los accesos de texto.


## Validación v0.10.1
- LogicTest, AppSearchTest, LauncherFeaturesTest y PinnedGeometryTest superados. La última prueba comprueba explícitamente el widget encima de las respuestas, anclado al encabezado, y 20.000 combinaciones de tamaños sin solapamiento.
- APK compilado y firmado con el certificado anterior; motor nativo conservado. Pendiente prueba visual en dispositivo Android real.


## Validación v0.11.0
- LogicTest, AppSearchTest, LauncherFeaturesTest, PinnedGeometryTest y TickerTest superados. TickerTest comprueba el separador entre apps, contenido acotado, recencia, deduplicación, avance positivo de la animación y repetición sin superponer tiras.
- Compilación Java/recursos y empaquetado APK, firma y alineación verificados. Motor nativo sin cambios.
- Pendiente probar en Android real: concesión y revocación del acceso, recepción/eliminación de notificaciones, fluidez de animación, selección de cada aviso en movimiento y comportamiento específico del fabricante. Las pruebas de escritorio no validan la concesión del permiso ni el dibujo físico.


## Validación v0.11.1
- Pruebas Java de contexto/modelos, aplicaciones, temas, posición de widgets y ticker superadas; PinnedGeometryTest verifica espacio adicional con el encabezado de una fila. APK firmado y alineado; librerías de inferencia sin cambios.
- Pendiente comprobar visualmente en un Android real las dimensiones del ticker junto a ⋮ y el tirador de ventana flotante.
