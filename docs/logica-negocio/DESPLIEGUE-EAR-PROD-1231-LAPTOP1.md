# Despliegue EAR prod-1231 — «Devolución al partícipe» devuelve el sobrante de la carga Petro (lap-saa-1, 2026-12-31)

**Lo despliega el líder.** El equipo `lap-saa-1` no despliega. **Tiene que estar en producción antes de procesar
la carga de Petro de diciembre de 2026.**

## El EAR

- **Archivo:** `C:\ears\Asoprep\prod-1231\SaaEAR.ear` (laptop GN-LIDE01).
  - SHA-256 `BEA57C25AAAE18BB68DC6852F1088900363799980435106B2A63FCF6E9E6AAF7`.
  - Tamaño: 64.140.275 bytes.
- **Es prod-1229b (lo que corre en producción desde el 29-dic) con un solo cambio:** el `saaBE.war` se reconstruyó.
  - **Backend:** saaBE `34c3dc57` (base de prod-1228) más `b038ff42` (NC de compra, igual que prod-1229) más
    `c60b7a40` (P5b). Se aplicaron con cherry-pick sin commit en un worktree temporal desligado
    (`C:\work\saaBE\wt\ear-p5b`) y se armó con `mvn -o clean package -DskipTests`.
  - **Frontend:** el mismo `SaaFE.war` de prod-1229b (saaFE `4c10179e`). `META-INF/application.xml`, `MANIFEST.MF`
    y `assets/img` también son los de prod-1229b. Los cuatro se comprobaron byte a byte.
- **No lleva D-325** (mora sobre el capital pendiente, `8e3f764b`/`83cb4a4e`). Comprobado: `DetallePrestamo.class`
  no mapea `DTPRFCIM`. Entre el Java de este EAR y `main`, `CargaArchivoPetroServiceImpl` difiere en una sola línea:
  el texto de una novedad que trae D-325.

## Qué trae

Diseño: `petro/P5B-DESTINO-SOBRANTE-SIEMPRE.md`. Reglas vigentes: sección P5 de `petro/REGLAS-CARGA-PETRO.md`.

1. **Con destino «devolución» (3) o «aporte» (2), el sobrante se devuelve o va al aporte siempre**, aunque el
   préstamo tenga cuotas futuras. Al motor va solo lo exigible al corte: atrasos, mora al corte y cuota del mes.
   Ya no depende de `saa.petro.destinoAntesDeCascada`. Si esa propiedad sigue escrita en el servidor, queda inerte;
   no hace falta quitarla.
2. **Varios préstamos del mismo código Petro en la fila:** primero se cubre lo exigible de todos y solo después se
   devuelve lo que sobra. Orden: el préstamo de la cuota validada con el HS, y luego el resto.
3. **Destino «aporte»:** una sola fila APRT `EXCEDENTE_PETRO`, sin repartir por devengo. Además, `POST /dssb`
   rechaza un tipo de aporte que el partícipe no tiene.
4. **AH con destino 2/3:** no se anticipan meses posteriores al de la carga; el exceso va al destino.
5. **Afectación manual (AVPC) y destino a la vez:** se rechaza en dos momentos.
   - Al procesar, en el paso de validación y antes de tocar nada, con un mensaje por rol.
   - Al registrar el destino.
   Vale para los tres tipos de destino.
6. Si un destino aplica menos de lo que le tocaba, queda la novedad bloqueante «Destino elegido sin efecto». Nunca
   pasa en silencio.

**Sin cambios:**
- Con «siguiente cuota», sin destino y en el reproceso, todo queda igual.
- La contabilidad (línea 61 de la plantilla 21, 2.3.01.15.04) y la orden de pago POR_APROBAR en Tesorería.

**No trae el punto 6 del pedido** (la estimación en pantalla antes de procesar y el rótulo «Devuelto al
partícipe»). Va en una entrega posterior.

## Comprobado

- `mvn -q -o compile` en `main` y `mvn -o clean package` en el worktree del EAR.
- Pruebas `p5destino` 28/0 (incluye el reparto entre préstamos con los dos casos reales: sobrantes 334,23 y
  791,24). Pruebas `cargosncompra` 16/0, la NC de prod-1229, que sigue dentro.
- Dentro del EAR: `ReglaDestinoAntesDeCascada.class` trae `repartirSobreExigibles` y ya no menciona la propiedad.

## No verificado

- **Nada se corrió contra Oracle ni con una carga real.** Las pruebas son de las reglas puras; la integración en
  `CargaArchivoPetroServiceImpl` se verificó leyendo el diff.
- Las 11 pruebas funcionales del pedido las corre el usuario con una carga nueva subida desde la pantalla. El
  reproceso no sirve, porque no vuelve a aplicar el destino. Las críticas son tres:
  - la 1: devolución en 67231 y 70893;
  - la 4: «siguiente cuota» igual que hoy;
  - la 10: una carga sin destinos 2/3 igual que con prod-1228 (`crd/sql/426` sirve para comparar).

## Antes de desplegar

- **Scripts:** ninguno. **Propiedades:** ninguna.
- Verificar el hash en el servidor: `Get-FileHash <ruta>\SaaEAR.ear -Algorithm SHA256` → `BEA57C25…E9E6AAF7`.

## Después de desplegar

1. Abrir `/Saa/`: debe cargar el inicio de sesión.
2. Revisar los destinos registrados para la carga de diciembre **antes** de procesarla. Si un partícipe tiene AVPC
   y destino a la vez, el proceso se va a negar con su rol en el mensaje: hay que anular uno de los dos.
3. Procesar la carga de diciembre. Con destino 3 en 67231 y 70893, comprobar:
   - noviembre y diciembre quedan pagadas;
   - enero queda sin pagos;
   - la devolución es de alrededor de 334,23 y 791,24, con una orden de pago por aprobar cada una.

## Lo que viene después (secuencia)

1. Cerrar la cartera de diciembre.
2. Correr `crd/sql/lap1-20`: los pasos 1 a 3 se pueden correr ya, y el paso 4 va después del cierre.
3. Desplegar el EAR B desde `main`, con D-325 y P5b.
4. Generar el TXT de enero, antes del 10-ene-2027.

## Vuelta atrás

prod-1229b (`C:\ears\Asoprep\prod-1229b\SaaEAR.ear`). Volver atrás reactiva el defecto: con destino «devolución»,
el sobrante vuelve a ir a las cuotas siguientes.
