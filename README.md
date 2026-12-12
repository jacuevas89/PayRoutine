# PayRoutine

PayRoutine es una aplicación Android de finanzas personales desarrollada para el Taller de Proyecto de Especialidad de la carrera Técnico en Programación y Análisis de Sistemas de AIEP.

Su objetivo es ayudar a organizar ingresos, gastos, presupuestos y pagos pendientes en un solo lugar. Usa Kotlin, Jetpack Compose y Material 3. Los datos financieros se almacenan en el dispositivo mediante Room y SQLite.

La **versión 1.0** corresponde al prototipo funcional del proyecto, o producto mínimo viable (MVP). La versión de la aplicación se define en [`app/build.gradle.kts`](app/build.gradle.kts).

## Funciones del MVP

- Registrar y consultar ingresos y gastos con monto, fecha, categoría y una nota opcional.
- Definir un presupuesto mensual general o por categorías, habilitar la generación automática y consultar el consumo y los excesos.
- Organizar pagos pendientes y cuotas, consultar sus vencimientos y programar recordatorios.
- Consultar el saldo mensual, los totales de ingresos y gastos, y la distribución de gastos por categoría.

## Descargar el prototipo

PayRoutine 1.0 es el prototipo funcional (MVP) del proyecto. El APK de depuración es compatible con Android 8.0 (API 26) o superior.

- [Descargar PayRoutine 1.0 para Android (.apk)](https://github.com/jacuevas89/PayRoutine/releases/download/v1.0/PayRoutine-v1.0-mvp-aecc6e8.apk)
- [Ver las notas de la versión 1.0](https://github.com/jacuevas89/PayRoutine/releases/tag/v1.0)

## Compilar y ejecutar en Android Studio

### Requisitos

- Git y una versión de Android Studio compatible con el Android Gradle Plugin (AGP) configurado en el proyecto.
- Android SDK **37** para compilar. El proyecto también apunta a la API 37 (`targetSdk`).
- **JDK 21** para ejecutar Gradle con la configuración documentada. El módulo compila con compatibilidad de código y bytecode de **Java 17**.
- Un emulador o un teléfono con **Android 8.0 (API 26) o superior** para ejecutar la aplicación.
- Conexión a internet durante la configuración inicial para descargar Gradle y las dependencias.

### Pasos

1. Clona el repositorio y entra a su carpeta raíz. Para revisar una entrega en particular, selecciona la rama correspondiente.

   ```powershell
   git clone https://github.com/jacuevas89/PayRoutine.git
   cd PayRoutine
   ```

2. En Android Studio, usa **Open** y selecciona la carpeta raíz que contiene `settings.gradle.kts`.
3. En **SDK Manager**, instala la plataforma Android SDK 37. En los ajustes de **Gradle**, selecciona JDK 21 en **Gradle JDK** y sincroniza el proyecto.
4. En **Device Manager**, inicia un emulador con API 26 o superior. También puedes conectar un teléfono por USB, activar la depuración USB y autorizar el computador cuando Android lo solicite.
5. Selecciona la configuración `app` y el dispositivo de destino. Pulsa **Run** para compilar, instalar y abrir PayRoutine.

Desde la raíz del proyecto, compila el APK de depuración con el siguiente comando de Windows.

```powershell
.\gradlew.bat :app:assembleDebug
```

El archivo generado queda en `app/build/outputs/apk/debug/app-debug.apk`. En macOS y Linux, usa `./gradlew` con las mismas tareas.

La versión del AGP y las dependencias se declaran en el [catálogo de versiones](gradle/libs.versions.toml). El [Gradle Wrapper](gradle/wrapper/gradle-wrapper.properties) fija la distribución de Gradle. Los módulos y repositorios de dependencias se configuran en [`settings.gradle.kts`](settings.gradle.kts).

## Estructura del código

La aplicación usa la arquitectura MVVM y se organiza en el módulo `app`. El código Kotlin principal está en `app/src/main/java/cl/payroutine`.

| Ruta dentro del paquete principal | Responsabilidad |
| --- | --- |
| [`ui/pantallas`](app/src/main/java/cl/payroutine/ui/pantallas) | Pantallas y componentes de interfaz hechos con Jetpack Compose y Material 3. |
| [`ui/navegacion`](app/src/main/java/cl/payroutine/ui/navegacion) | Rutas y navegación entre pantallas. |
| [`ui/theme`](app/src/main/java/cl/payroutine/ui/theme) | Colores, tema y tipografía. |
| [`viewmodel`](app/src/main/java/cl/payroutine/viewmodel) | Estado de las pantallas y acciones iniciadas desde la interfaz. |
| [`datos/repositorio`](app/src/main/java/cl/payroutine/datos/repositorio) | Operaciones de datos que usan los ViewModels. |
| [`datos/local`](app/src/main/java/cl/payroutine/datos/local) | Base de datos Room, entidades, DAO, migraciones y preferencias locales de tema. |
| [`recordatorios`](app/src/main/java/cl/payroutine/recordatorios) | Programación, restauración y publicación de avisos de Android. |

Las pantallas observan el estado expuesto por los ViewModels y les delegan las acciones del usuario. Los ViewModels recurren al repositorio, que consulta o modifica los registros mediante los DAO de Room. Cuando cambian los datos observados, la interfaz recibe el estado actualizado.

El monograma y los iconos de la interfaz están en [`app/src/main/res/drawable-nodpi`](app/src/main/res/drawable-nodpi).

## Almacenamiento local

- **Room sobre SQLite** guarda el perfil, los movimientos, las categorías, los presupuestos, los pagos y sus cuotas, la configuración de los recordatorios, el historial de avisos y los consejos de ahorro.
- **SharedPreferences** guarda en el dispositivo el tema elegido en PayRoutine. Su implementación está en [`PreferenciasTema.kt`](app/src/main/java/cl/payroutine/datos/local/PreferenciasTema.kt).

[`BaseDatosPayRoutine.kt`](app/src/main/java/cl/payroutine/datos/local/BaseDatosPayRoutine.kt) declara las entidades, la versión del esquema y las migraciones automáticas o manuales. Las migraciones permiten abrir una base existente después de actualizar la app y conservar sus registros. Los archivos de [`app/schemas`](app/schemas) describen la estructura exportada por Room para cada versión. Al cambiar una entidad, revisa la migración correspondiente y conserva el nuevo esquema exportado en Git.

## Pruebas automatizadas

| Tipo | Dónde están | Qué comprueban |
| --- | --- | --- |
| Unitarias | [`app/src/test`](app/src/test) | Lógica que se ejecuta en el computador. Por ejemplo, `PesosEnterosTest.kt` comprueba la distribución de montos y los separadores de miles. |
| Instrumentadas | [`app/src/androidTest`](app/src/androidTest) | Pantallas, navegación y almacenamiento en Android. Por ejemplo, `NavegacionPayRoutineTest.kt` comprueba recorridos y la apertura del vencimiento correcto desde un aviso. |

Desde Android Studio, abre una clase de prueba y usa el botón **Run** junto a la clase o al método. En Windows, ejecuta el siguiente comando desde la raíz del proyecto para correr las pruebas unitarias.

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

Para las instrumentadas, inicia un emulador o conecta un teléfono con depuración USB y ejecuta el siguiente comando.

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest
```

## Solución de problemas

| Problema | Qué revisar |
| --- | --- |
| Gradle falla durante la sincronización | Comprueba el **Gradle JDK**, la conexión y la compatibilidad de Android Studio con el AGP configurado. Vuelve a sincronizar. |
| Android Studio informa que falta el SDK | Instala Android SDK 37 desde **SDK Manager** y vuelve a sincronizar el proyecto. |
| El teléfono no aparece como destino | Comprueba la depuración USB, acepta la autorización en el teléfono y verifica que el cable permita transferir datos. |
| Un recordatorio no aparece | Abre **Ajustes → Recordatorios** y revisa el estado de los permisos. Completa la autorización de notificaciones y el acceso a alarmas exactas cuando Android lo solicite. Confirma que el aviso esté activado y tenga un horario configurado. |


