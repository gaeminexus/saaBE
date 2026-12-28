# Despliegue EAR prod-1228 — TXT de Petro sin pagos anulados (lap-saa-1, 2026-12-28)

**Lo despliega el líder.** El equipo `lap-saa-1` no despliega. **Tiene que estar en producción antes de generar el
TXT de Petro de enero de 2027.**

## El EAR

- **Archivo:** `C:\ears\Asoprep\prod-1228\SaaEAR.ear` (laptop GN-LIDE01), SHA-256
  `551A8D7D4D30F80584F5E63F0EA154124461C5157D0BFC20C0804D8D2A08D312`, 64.139.611 bytes.
- **Es prod-1223d con un solo cambio:** el `saaBE.war` reconstruido.
  - **Backend:** saaBE `34c3dc57` (origin/main), worktree limpio, `mvn -o clean package -DskipTests`. Desde
    `c49dcd0b` (prod-1223d) el único cambio de código es `34c3dc57`.
  - **Frontend:** el mismo `SaaFE.war` de prod-1223d (saaFE `f7a4a828`; saaFE no cambió). Comprobado byte a byte.
  - `META-INF/application.xml`, `MANIFEST.MF` y `assets/img`: los de prod-1223d, sin tocar.

## Qué trae

**crd/petro** (`34c3dc57`): el generador del TXT de Petro
(`GeneracionArchivoPetroServiceImpl.obtenerPagosPorCuota`) suma solo los pagos **vigentes** (`PGPRANUL` nulo o 0) al
calcular el saldo de cada cuota. Antes restaba también los anulados y pedía de menos: en el TXT de diciembre de 2026
fueron 2.933,67 en 45 cuotas de 36 préstamos, y 5 cuotas (330,54) no salieron. El mismo mapa alimenta la cuota, el
seguro de incendio (HS) y la marca de cuota parcial, así que se corrigen los tres. Es el criterio que ya usa la carga
(C4). Doc: `petro/REGLAS-GENERACION-PETRO.md`, regla del saldo pendiente.

Trae también lo de prod-1223d y anteriores, incluida la precancelación con fecha de pago anterior a hoy
(`2f0568ad`, desde prod-1221b).

## Comprobado

- `mvn -q -o compile`; pruebas de petro: avance de aplicación 28/0, cruce por aplicar 25/0, lote de carga 15/0.
- Dentro del EAR: la clase del generador trae el filtro `p.anulado IS NULL OR p.anulado = 0`, y la de pagos sigue
  trayendo la corrección de la precancelación.

## No verificado

- **El filtro no se ejecutó contra Oracle.** No hay prueba unitaria que lo cubra: vive en la JPQL, y los cálculos del
  saldo son privados del EJB (una prueba sobre ellos pasaría igual con o sin el arreglo).
- No se generó enero con el código anterior y con el nuevo sobre una base de pruebas.

## Antes de desplegar

- **Scripts:** ninguno. **Propiedades:** ninguna nueva (la de prod-1223d, `saa.rhh.vacacionesGozadasAlSueldo`, si
  no se encendió todavía).
- Verificar el hash en el servidor: `Get-FileHash <ruta>\SaaEAR.ear -Algorithm SHA256` → `551A8D7D…2A08D312`.

## Después de desplegar

1. Abrir `/Saa/`: debe cargar el inicio de sesión.
2. **Antes de enviar el TXT de enero 2027:** el líder corre `sql/02-enero-2027.sql` del pedido (solo lectura) en
   producción y comprueba que el archivo pide el saldo real de esos préstamos (37 préstamos, 3.107,51 medidos con la
   copia del 18-dic; cambia algo tras aplicar el descuento de diciembre). Los préstamos que no salen en la consulta
   deben pedir lo mismo que habrían pedido antes.

## Vuelta atrás

prod-1223d (`C:\ears\Asoprep\prod-1223d\SaaEAR.ear`).
