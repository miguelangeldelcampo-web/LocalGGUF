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
