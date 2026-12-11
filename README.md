# Asistencia QR

Aplicación Android en Kotlin y API Spring Boot con PostgreSQL. Android usa una única API y el backend mantiene los datos de todos los dispositivos en PostgreSQL. El tráfico entre Android y Spring Boot usa HTTPS en el entorno público.

## Instalar el APK

Descarga el APK firmado, ábrelo en Android e inicia sesión con una cuenta habilitada. El archivo ya incluye la URL pública de Railway. Si tienes una versión anterior, instala el nuevo APK sobre esa instalación para actualizar. [Descargar la última versión para Android](https://github.com/alexisgg11/movil_asistencia/releases/latest/download/AsistenciaQR.apk)

Desde la versión 1.3.2, la app muestra **Actualizar** cuando GitHub publica una compilación más reciente. El botón abre la descarga directa del APK en el navegador del teléfono. Cuando termine, abre el archivo descargado y confirma la instalación en Android.

## Stack

| Capa | Tecnología | Para qué se usa |
| --- | --- | --- |
| App Android | Kotlin y corutinas | Implementan la lógica de la app y ejecutan las peticiones fuera del hilo de interfaz. |
| Interfaz | Jetpack Compose, Material 3, Activity Compose y Compose Canvas | Construyen las pantallas, los controles y las gráficas del panel. |
| Estado y ciclo de vida | AndroidX Core KTX, Lifecycle, ViewModel y StateFlow | Mantienen el estado de la UI y sincronizan las peticiones con el ciclo de vida de la pantalla. |
| HTTP y JSON en Android | `HttpURLConnection` y `org.json` | Envían peticiones HTTPS a Spring Boot y convierten las respuestas en modelos de la app. |
| Escaneo QR | CameraX y ZXing | CameraX entrega los cuadros de la cámara. ZXing lee los códigos en Android y genera el QR fijo del carné en Java. |
| Ubicación y mapa | Android LocationManager, AndroidX WebKit, Leaflet y OpenStreetMap | Sitúan el puesto, dibujan el radio de la sede y cargan las teselas del mapa. |
| Sesión local | SharedPreferences y Android Keystore | Guardan de forma cifrada el vínculo que permite mostrar el QR personal al volver a abrir la app. |
| Compilación Android | Android Studio, Gradle Wrapper, Android Gradle Plugin y Android SDK | Sincronizan dependencias, compilan la app y preparan las variantes de ejecución y prueba. El catálogo está en `gradle/libs.versions.toml`. |
| Compatibilidad Android | `desugar_jdk_libs` | Permite usar API de Java, como `java.time`, en versiones de Android compatibles con la app. |
| Backend | Java 17, Spring Boot y Maven | Compilan, empaquetan y ejecutan la API y los servicios de asistencia. |
| API REST | Spring MVC, Bean Validation y Jackson | Definen las rutas, comprueban las entradas y serializan las respuestas JSON. |
| Datos | Spring JDBC, HikariCP y controlador PostgreSQL JDBC | Ejecutan consultas y transacciones con un grupo de conexiones reutilizables. |
| Base de datos y migraciones | PostgreSQL y Flyway | PostgreSQL guarda fichas, horarios, roles, marcaciones, fotos y PDF de carnés. Flyway aplica las migraciones SQL al iniciar. |
| Documentos | Apache PDFBox y Apache POI | PDFBox genera carnés, horarios y reportes PDF. POI genera reportes y exportaciones XLSX. |
| Activación web | HTML, CSS y JavaScript | Presentan el formulario que abre el trabajador desde el navegador para elegir su clave de seis dígitos. |
| Correo | Gmail API, OAuth 2.0 y Jakarta Mail | Autorizan el envío desde Gmail y construyen el mensaje MIME con el enlace de activación, la descarga del APK y el carné adjunto. |
| Correo alternativo | Resend API | Ofrece otro proveedor mediante `MAIL_MODE=resend`. |
| Consulta de identidad | APISPERU, mediante Spring RestClient | Busca los nombres y apellidos por DNI desde el backend cuando se configura `APISPERU_TOKEN`. |
| Despliegue | Docker y Railway | Docker empaqueta el backend. Railway publica la API por HTTPS y la conecta a PostgreSQL por la red privada. |
| Pruebas | JUnit, AndroidX Test, Compose UI Test, Espresso, Spring Boot Test, AssertJ y Awaitility | Cubren la lógica, la interfaz en el emulador y los recorridos que escriben o leen PostgreSQL. |
| Distribución | Git, GitHub, GitHub Releases, ADB, `zipalign` y `apksigner` | Git y GitHub gestionan las ramas y PR. Las herramientas de Android alinean, firman, verifican e instalan el APK. Releases ofrece la descarga pública. |

## Estructura del código

| Proyecto | Carpetas | Responsabilidad |
| --- | --- | --- |
| Android | `MainActivity.kt`, `app/AsistenciaApp.kt` | La actividad delega el arranque en `AsistenciaApp.kt`, donde se configuran la ventana, el tema y las dependencias. |
| Android | `ui/navigation` | Estado de la sesión y navegación entre módulos. |
| Android | `ui/login`, `ui/qr`, `ui/attendance`, `ui/history`, `ui/dashboard`, `ui/people`, `ui/profile`, `ui/settings` | Pantallas y diálogos de cada módulo. Los controles compartidos están en `ui/components`. |
| Android | `domain/model`, `domain/repository`, `data/remote`, `data/device`, `data/update` | Modelos, contratos de acceso a datos y adaptadores. |
| Spring Boot | `controller/labor`, `dto/labor`, `service`, `model/labor` | Rutas HTTP, solicitudes validadas, reglas de negocio y modelos laborales. |
| Spring Boot | `repository/jdbc`, `storage`, `document`, `integration` | Consultas en PostgreSQL, fotos, generación de archivos y servicios externos. |

## Recorrido de una petición

~~~mermaid
flowchart TD
    A["Pantalla Android · Jetpack Compose"] --> B["LaborViewModel"]
    B -->|"Llama al repositorio"| C["HttpLaborRepository · ApiTransport"]
    C -->|"Petición HTTPS con JSON o formulario"| D["LaborController · Spring MVC"]
    D -->|"Valida entrada, sesión y permisos"| E["Servicios de aplicación"]
    E -->|"Lee o escribe mediante JDBC"| F[("PostgreSQL")]
    F -->|"Devuelve los datos de la operación"| E
    E -->|"Entrega el resultado de negocio"| G["Respuesta HTTP con JSON, PDF o XLSX"]
    G --> H["Android · actualiza la pantalla o guarda el archivo"]
~~~

En una marcación, CameraX captura el QR, ZXing lo decodifica y la app envía el código y la ubicación del puesto. El backend valida la sede, el horario y la vigencia del QR. Con el QR de un carné, el puesto muestra la foto y envía la confirmación antes de que el backend guarde la asistencia. La pantalla recibe la marcación registrada en PostgreSQL.

En una invitación, el administrador inicia el envío desde **Personas**. El backend guarda la invitación con vigencia de 24 horas y prepara el carné PDF. Gmail entrega el enlace que lleva al formulario web y la descarga de Android. El trabajador confirma su clave en el navegador y el servidor activa el acceso en PostgreSQL. El enlace del APK redirige al archivo `AsistenciaQR.apk` del Release más reciente. [Enlaces a Releases en GitHub](https://docs.github.com/en/repositories/releasing-projects-on-github/linking-to-releases)

## Probar la app en Android Studio

1. Abre la carpeta raíz del proyecto en Android Studio y espera la sincronización de Gradle.
2. Selecciona **app** y un emulador o teléfono, y pulsa **Run**.
3. Inicia sesión con una cuenta habilitada.

Con acceso a Internet, la app se conecta por HTTPS a Railway desde cualquier red. La configuración pública está en `config/android-public.env`, de modo que **Run** funciona al abrir una copia del proyecto. [Backend de Asistencia QR](https://movil.up.railway.app/api/salud)

Gradle lee `ASISTENCIA_API_URL` durante la compilación. Tiene prioridad el parámetro `-P`, seguido de la variable de entorno, el archivo `.env` de la raíz y la configuración pública. El APK solo incorpora la URL elegida. Las credenciales de PostgreSQL, correo y APISPERU se configuran en el backend.

## Desarrollo con un backend local

1. Configura PostgreSQL y crea una base vacía o reutiliza la del proyecto. Crea `backend/.env` con `DB_URL` como URL JDBC, `DB_USER` y `DB_PASSWORD`. Flyway actualiza el esquema `asistencia_qr` y preserva las cuentas y los registros anteriores. Guarda las credenciales de desarrollo en ese archivo local.
2. Si la base todavía no tiene administración, completa `ADMIN_DNI`, `ADMIN_NAME` y `ADMIN_PASSWORD`. Arranca el servicio, verifica el acceso y retira esas variables de aprovisionamiento.
3. Para probar activaciones locales, configura `MAIL_MODE=preview` y `PUBLIC_BASE_URL=http://10.0.2.2:8084`. Genera un secreto de 32 bytes en PowerShell y guarda el resultado directamente en `LABOR_SECRET`.

```powershell
$serverSecret = [Convert]::ToBase64String([System.Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
```

4. Compila la API y arráncala desde la carpeta del backend.

```powershell
Set-Location C:\Android\movil_final\backend
mvn package
java -jar target/asistencia-qr-api-1.0.0.jar
```

5. Si necesitas probar el backend local desde el emulador, ejecuta este comando desde la raíz. La variante de prueba se instala por separado.

```powershell
.\gradlew.bat :app:installDebug -PASISTENCIA_API_URL=http://10.0.2.2:8084 -PASISTENCIA_EMULATOR_TEST=true
```

6. Inicia sesión como administrador. En Personas crea el área, el cargo y la ficha con correo, carga una foto oficial y asigna un horario. Configura sede, radio y franja de marcación. Desde **Acceso y carné**, pulsa **Emitir y enviar**. La vista previa abre el enlace temporal y usa datos de esa base. El puesto requiere ubicación reciente y cámara autorizada.
7. El trabajador elige y confirma su clave desde el enlace, y entra con DNI y clave. En el puesto, el QR móvil se registra al validarse. El carné muestra la foto oficial y el administrador o portero confirma la marcación. El PDF de la ficha es el mismo archivo que se adjunta al correo.

## PostgreSQL de Railway

1. En el proyecto de Railway, abre **New → Database → PostgreSQL**. La base y el backend deben estar en el mismo proyecto y entorno para comunicarse por la red privada.
2. En **Variables** del servicio Spring Boot, añade estas referencias. Si tu base tiene otro nombre de servicio, reemplaza `Postgres` por el nombre exacto.

```text
DB_URL=jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}?sslmode=require
DB_USER=${{Postgres.PGUSER}}
DB_PASSWORD=${{Postgres.PGPASSWORD}}
DB_POOL_MAX=4
DB_POOL_IDLE=0
```

3. Flyway crea el esquema `asistencia_qr` al iniciar con una base vacía. Para migrar, audita las cuentas, fichas, jornadas y marcaciones en una copia de la base local y conserva los registros de uso real. Haz el respaldo con `pg_dump` fuera del repositorio y restáuralo en la base de destino antes del primer arranque. Conserva `LABOR_SECRET` del origen si hay claves activadas que deban seguir funcionando.
4. Si el origen tiene fotos de una versión anterior, inicia una copia local del backend con `PROFILE_IMPORT_LEGACY=true` y `PROFILE_STORAGE_PATH` apuntando a la carpeta original. Las fotos se incorporan a PostgreSQL conservando sus identificadores. Verifica que `SELECT count(*) FROM asistencia_qr.foto_perfil WHERE jpeg IS NULL;` devuelve cero antes del respaldo. El backend reporta una foto faltante y revierte la importación para que puedas corregir la copia.
5. Para restaurar con PostgreSQL privado, usa un túnel autenticado de la CLI de Railway. `railway connect Postgres --ssh --tunnel-only` abre la conexión local para `pg_restore`. Mantén el respaldo y las credenciales del túnel fuera del repositorio.

[PostgreSQL de Railway](https://docs.railway.com/databases/postgresql) · [Variables entre servicios](https://docs.railway.com/variables) · [Túnel privado para PostgreSQL](https://docs.railway.com/cli/connect)

## Publicar el backend en Railway

1. Crea un servicio para Spring Boot en el mismo entorno que PostgreSQL.
2. Configura las referencias de PostgreSQL y `LABOR_SECRET` en **Variables**. Asegura `SERVER_ADDRESS=0.0.0.0` y usa el puerto de `PORT`. En una base vacía, añade temporalmente las variables `ADMIN_DNI`, `ADMIN_NAME` y `ADMIN_PASSWORD` de aprovisionamiento. Si solo vas a usar la asistencia laboral, configura `LEGACY_JOBS_ENABLED=false`.
3. El volumen de PostgreSQL conserva las fichas, fotos comprimidas y PDF emitidos. Las fotos se sirven por la API autenticada.
4. Despliega Spring Boot. Configura `/backend` como directorio raíz del servicio. Si usas la CLI de Railway, desde la raíz local del proyecto usa `railway link` y `railway up ./backend --path-as-root --service <nombre-del-backend>`. La raíz de la compilación debe contener el `Dockerfile`.
5. En **Settings → Networking → Public Networking**, pulsa **Generate Domain** y abre `https://<servicio>.up.railway.app/api/salud`. Si cambias el dominio, actualiza `PUBLIC_BASE_URL` en Railway y `ASISTENCIA_API_URL` para la siguiente compilación de Android. En el backend también puedes asignar `PUBLIC_BASE_URL=https://${{RAILWAY_PUBLIC_DOMAIN}}` después de crear el dominio.

[Despliegue con la CLI](https://docs.railway.com/cli/deploying) · [Dominios HTTPS](https://docs.railway.com/networking/domains/working-with-domains) · [Límites de volúmenes](https://docs.railway.com/volumes/reference)

## Correo con Gmail

Gmail envía las invitaciones por HTTPS desde la cuenta autorizada. El enlace de activación usa el dominio de Railway.

1. Accede a Google Cloud con el Gmail remitente y crea un proyecto en **Modo Personal**. Elige un cliente OAuth de tipo **Aplicación web** y agrega `https://developers.google.com/oauthplayground` como URI de redirección autorizada. Habilita la **API de Gmail** en ese mismo proyecto.
2. Abre OAuth Playground. En el engranaje, selecciona **Use your own OAuth credentials**, introduce los valores de ese cliente y usa **Access type → Offline**. En el primer paso, autoriza el alcance `https://www.googleapis.com/auth/gmail.send` con la misma cuenta.
3. Pulsa **Exchange authorization code for tokens** y copia el **Refresh token**. Guarda los valores en **Variables** del servicio Spring Boot en Railway y aplica el cambio.

| Variable | Valor |
| --- | --- |
| `GMAIL_FROM` | Dirección del Gmail autorizado |
| `GMAIL_CLIENT_ID` | ID del cliente OAuth |
| `GMAIL_CLIENT_SECRET` | Secreto del cliente OAuth |
| `GMAIL_REFRESH_TOKEN` | Refresh token obtenido con el cliente |
| `MAIL_MODE` | `gmail` |
| `PUBLIC_BASE_URL` | URL pública HTTPS del backend |
| `APK_RELEASE_URL` | URL HTTPS opcional. El valor por defecto descarga `AsistenciaQR.apk` del Release más reciente. Si eliges otro destino, usa una URL estable que también siga la última publicación. |

4. Desde **Acceso y carné**, emite una invitación a un correo de prueba que puedas revisar. Comprueba el enlace de activación, el de descarga para Android y el PDF adjunto.

[Modo Personal de Google Cloud](https://console.cloud.google.com/auth/overview/personal) · [Habilitar Gmail API](https://console.cloud.google.com/apis/library/gmail.googleapis.com) · [OAuth Playground](https://developers.google.com/oauthplayground/) · [Variables de Railway](https://docs.railway.com/variables)

## Correo con Resend

1. En **Domains → Add Domain**, agrega un dominio o subdominio cuyo DNS puedas administrar. Publica los registros de envío que muestra Resend, incluido DKIM y los registros SPF y MX del retorno. Pulsa **Verify DNS Records** y espera a que el dominio quede verificado para envío.
2. En **Variables** del backend de Railway, usa `MAIL_MODE=resend`, guarda la clave de envío de la cuenta como `RESEND_API_KEY` y configura `MAIL_FROM` con una dirección del dominio verificado, por ejemplo `Asistencia QR <asistencia@avisos.tudominio.com>`. Mantén `PUBLIC_BASE_URL` con la URL HTTPS pública del backend para el enlace de activación. Aplica los cambios en Railway.
3. Desde **Acceso y carné**, emite una invitación de prueba a un correo que puedas revisar. En **Emails** de Resend, comprueba la entrega y revisa en el destinatario el enlace de 24 horas y el PDF. Si hay una invitación vigente con error, usa **Reintentar envío**.
4. Para probar con la cuenta propietaria de Resend puedes usar `MAIL_FROM=onboarding@resend.dev` y dirigir el envío al correo asociado a esa cuenta.

[Verificar el dominio en Resend](https://resend.com/docs/add-a-domain) · [Destinatarios de prueba](https://resend.com/docs/knowledge-base/403-error-resend-dev-domain) · [Permisos de las claves](https://resend.com/changelog/new-api-key-permissions)

Para activar la consulta de DNI, configura `APISPERU_TOKEN` en Railway. El formulario permite registrar los nombres manualmente.

## Pruebas

- Backend `mvn verify`. Para activar las pruebas de integración existentes, indica `QR_TEST_DB_URL`, `QR_TEST_DB_USER` y `QR_TEST_DB_PASSWORD` para un PostgreSQL de pruebas independiente.
- Android `.\gradlew.bat :app:testDebugUnitTest`. La prueba instrumentada `LaborEmulatorTest` usa una ficha con invitación, un carné generado, una sede y horarios de prueba. Compila los APK con `-PASISTENCIA_EMULATOR_TEST=true` para instalarlos con un identificador separado.
- La prueba de persistencia de fotos usa `QR_PHOTO_TEST_DB_URL`, `QR_PHOTO_TEST_DB_USER`, `QR_PHOTO_TEST_DB_PASSWORD` y `QR_PHOTO_TEST_STORAGE`. Apunta las pruebas a una base independiente y a una carpeta temporal.
- La prueba de envío con Gmail usa `QR_GMAIL_TEST_DB_URL`, `QR_GMAIL_TEST_DB_USER` y `QR_GMAIL_TEST_DB_PASSWORD`. Usa una base independiente para comprobar la invitación, el PDF y los reintentos con Google simulado.

## Flujo de cambios en GitHub

1. Crea una rama desde `main` con un nombre que describa el cambio, como `fix/validacion-dni`, `feature/reporte-mensual` o `docs/instalacion`.
2. Escribe los commits y los títulos de los pull requests con el formato `tipo/modulo: descripción`. Por ejemplo, `fix/personas: valida el formato del DNI`.
3. Abre un pull request hacia `main` y verifica el cambio. Usa **Squash and merge** para dejar un commit por pull request en `main`. GitHub elimina la rama de trabajo después de integrarla.

## Versiones de Android

- Usa un `versionName` visible, como `1.2` o `1.2.1`, e incrementa `versionCode` en cada publicación. Firma con la misma clave de distribución para actualizar las instalaciones existentes.
- Integra el cambio de versión por PR. Etiqueta en GitHub el commit integrado que corresponde al APK verificado, por ejemplo `v1.2`.
- Adjunta el APK firmado como `AsistenciaQR.apk` y marca el Release como el más reciente. Conserva ese nombre de archivo en las siguientes versiones para que el mismo enlace de las invitaciones siga descargando el APK vigente.
- Indica la compilación en la etiqueta del archivo, por ejemplo `versionCode=6`, o en las notas del Release, por ejemplo `compilación 6`. Así el aviso de la app puede distinguir compilaciones con el mismo número de versión visible.
