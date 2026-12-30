# Estado del equipo `lap-saa-2` (laptop GN-LIDE01)

Lo mantiene **solo** este equipo. No compartir con otros equipos.

## Alcance

- Árbitro: `lap-saa-2-arb`. Ejecutores: `lap-saa-2-be` (solo saaBE) y `lap-saa-2-fe` (solo saaFE).
- Módulos: **todo** (definido por el usuario el 2026-12-18). La lista de NO TOCAR **sigue sin definir**.
- Marcador de commit: `laptop2`. Todo va directo a `main`.
- En esta máquina también trabaja `lap-saa-1` (activo en cxp el 2026-12-18). Hay además 35 worktrees `cuadre/*`
  en `C:\work\saaBE\wt\`, que no son de este equipo y no se tocan.

## Entorno

- Maven 3.9.8 instalado el 2026-12-18 en `C:\Program Files\maven`. `mvn -q compile` OK.
- `correr-pruebas-documentostercero.sh`: 29 verificaciones, 0 fallos (línea base del 2026-12-18).
- Al arrancar la sesión, el checkout de saaBE estaba en la rama vieja `reproceso/c27b-1125d`, 644 commits detrás de
  `origin/main`. Otro equipo lo devolvió a `main` el 2026-12-18. **Antes de trabajar, mirar siempre
  `git branch --show-current`.**

## Frentes

### §1 — Estado de cuenta con el detalle de pagos (pedido del líder, 2026-12-18)
- Diseño y contrato: `docs/logica-negocio/cxp/API-ESTADO-CUENTA-DETALLE-PAGOS.md` (espejo en `saaFE/docs/cxp/`).
- **Código en `main`, solo compilado y probado sin base:**
  - saaBE `688a08cf`. `mvn -q compile` OK; pruebas 56/0; las 4 plantillas compiladas y con fill verificado
    (4 OK). El PDF de ejemplo se revisó a ojo.
  - saaFE `6c5b785`. `ng build --configuration development` OK.
- **Ejemplos con datos ficticios:** `C:\ears\Asoprep\estado-cuenta-detalle-pagos\ejemplos\` (cxc y cxp, con y sin
  titular, PDF y xlsx).
- **Sin verificar:** las JPQL nuevas (`left join a.anticipoOrigen`, la consulta de anticipos disponibles) no se
  corrieron contra Oracle. Las valida el líder con las pruebas del §6 del diseño.
- **Desvíos del BE, aceptados por el árbitro:**
  - la cabecera de titular del PDF va en `pageHeader` (sin titular no ocupa espacio, y con titular se repite en
    cada página);
  - en el XLS cambian dos encabezados («Valor de nota o anticipo» y «Sin aplicar o saldo a favor») y el ancho pasa
    de 2190 a 2440.
- **Caso límite:** un titular sin facturas en el rango pero con anticipos da 404, porque el saldo a favor se agrega
  después de `filas()`. Con `CON_SALDO` y saldo 0 pasa lo mismo.
- **EAR:** prod-1218, armado el 2026-12-18 desde `main` con el formato de `C:\ears\Asoprep\produccion`.
  - Archivo: `C:\ears\Asoprep\prod-1218\SaaEAR.ear`, SHA-256 `AA4BF1CE…AB9E5D9A`.
  - Nota: `DESPLIEGUE-EAR-PROD-1218-LAPTOP2.md`.
  - Es prod-1217c más este frente, así que lo reemplaza. Lo despliega el líder.
  - **Reemplazado por prod-1218b**, también armado el 2026-12-18: `C:\ears\Asoprep\prod-1218b\SaaEAR.ear`, SHA-256
    `D8A939FD…8F2E9BF5`. Lleva saaBE `e0bd100b` y saaFE `334876d`; es prod-1218 más los reportes de nómina y el
    «Subir XML» en ERROR de lap-saa-1. Sin scripts nuevos.

### §2 — ATS: nombre del cliente del exterior y aviso de identificación (2026-12-21)
- El DIMM rechazó el ATS por un cliente del exterior: identificación de 15 dígitos y nombre con un punto. Es una venta
  (el arriendo de un piso del edificio del fondo) y se declara con pasaporte (06), por decisión del usuario.
- Diseño: `docs/logica-negocio/sri/ATS-CLIENTE-EXTERIOR-DENOCLI-IDCLIENTE.md`.
- Código: `TextoAts` + `GeneradorAtsServiceImpl`. Compilado y con pruebas 20/0 (`correr-pruebas-textoats.sh`).
  Revisado por el árbitro.
- **El número de 15 dígitos lo sigue rechazando el DIMM:** el contador tiene que dar uno de hasta 13 caracteres. El
  código solo avisa.
- EAR: prod-1221 (`C:\ears\Asoprep\prod-1221\SaaEAR.ear`, SHA-256 `177FBD16…4061094C`), que reemplaza a prod-1218b.

### §3 — Firmado de licitud con la solicitud en comité (2026-12-21)
- **Defecto:** con la exigencia encendida, el comité no podía aprobar una solicitud de USD 10.000 o más sin el
  firmado, y en EN_APROBACION la solicitud no admitía adjuntos.
- Diseño: `docs/logica-negocio/crd/API-FIRMADO-CON-SOLICITUD-EN-COMITE.md` (espejo en saaFE).
- Código: BE `76052839` (pruebas 30/0, y las de omen-saa-1 37/0), FE `526c456` (`ng build` OK). Revisado por el
  árbitro.
- Amplía el trabajo de omen-saa-1 del 17-dic sin cambiar su comportamiento. Avisarles requiere autorización del
  usuario.
- EAR: prod-1221b (`C:\ears\Asoprep\prod-1221b\SaaEAR.ear`, SHA-256 `8AA9D0F2…C7EE469AE0A`), que reemplaza a
  prod-1221.

### §4 — Valor del día de vacaciones (2026-12-23, H-2)
- Diseño: `docs/logica-negocio/rhh/VALOR-DIA-VACACIONES-MESES-SIN-BASE.md`.
- Código: BE `eb2f7ddd`, pruebas 17/0. Revisado por el árbitro.
- La consulta C1 confirmó la causa: de enero a julio, `PVNM` tipo 3 tiene filas con valor pero sin base (carga
  histórica).
- La consulta C2 encontró 7 solicitudes de 2026: 3 en periodos cerrados (#21, #41, #62) y 4 en diciembre, abierto
  (#81 a #84).
- La consulta C3: varios saldos 2026 `'N'` tienen un valor del día por debajo del SBU/30. Por ejemplo, 9,84.
- EAR: prod-1223 (`C:\ears\Asoprep\prod-1223\SaaEAR.ear`, SHA-256 `ADEB7B6D…10B3156C`), que reemplaza a prod-1221b.
  El usuario confirmó que lo desplegó el 2026-12-23.
- **Solicitud #82:** su novedad se borró desde Novedades y la anulación se trababa. Se corrigió en BE `860a34e9`
  (pruebas 9/0).
- **Pantalla de Vacaciones:** filtros, textos en los botones y protección en Novedades
  (`rhh/PANTALLA-VACACIONES-FILTROS-Y-AYUDAS.md`). FE `e521f1d`.
- EAR prod-1223b: **DEFECTUOSO**. El sitio quedó dentro de `browser/` en el `SaaFE.war` y `/Saa/` respondía
  Forbidden. El usuario volvió a prod-1223.
- **Novedades sin anuladas en «Por aprobar»:** FE `f96342fc`.
- EAR: prod-1223c (`C:\ears\Asoprep\prod-1223c\SaaEAR.ear`, SHA-256 `75C52726…C9AE26422`), que reemplaza a
  prod-1223. Su `SaaFE.war` se comparó con el de prod-1223.
- **Diciembre, rehecho por el usuario el 2026-12-23** con prod-1223c:
  - las solicitudes #81 a #84 se anularon y se volvieron a crear;
  - los roles se verificaron en pantalla;
  - acreditación de 2026 con corte 2026-12-23: 21 acreditados.
- Pendiente de subir: FE `f7a4a828` (el aviso del periodo no cuenta las novedades anuladas). Entra en el próximo EAR.
- **Lección:** al volver a armar el `SaaFE.war`, el contenido de `dist/saaFE/browser/` va en la **raíz** del WAR.
  Antes de entregar, comparar la lista de archivos con la del EAR anterior.

### §5 — Nota de crédito de compra con un cargo que no se devuelve (2026-12-29)
- **Caso.** Una aseguradora emitió una NC por la cancelación de una póliza, autorizada por el SRI. La línea «Derecho de
  emisión» (0,45) es un cargo, pero en el XML va como línea positiva y la cabecera la resta. El asiento la sumaba como
  reverso de gasto: diferencia de 0,90 contra una tolerancia de 0,50, y la NC no se puede registrar. El proveedor
  confirmó por correo que la NC es correcta.
- **Defecto aparte:** el mensaje de error de la NC mostraba el importeTotal y la suma cruzados.
- Diseño: `docs/logica-negocio/cxp/NC-COMPRA-CARGOS-NO-DEVUELTOS.md`. Aprobado por el usuario. Prompt enviado a
  `lap-saa-2-be` el 2026-12-29.
- Código: BE `b038ff42`, pruebas 16/0, revisado por el árbitro. La NC fallida queda en estado ERROR: hay que volver a
  subir su XML (no basta con «Registrar»).
- EAR: prod-1229 (`C:\ears\Asoprep\prod-1229\SaaEAR.ear`, SHA-256 `2B94E615…2C0B503`). Es prod-1228 más
  `b038ff42`, **sin** el D-325 de lap-saa-1, que ya está en main y necesita su script.
- **Después:** volver a registrar la NC. El depósito del proveedor va por CXP → Pagos → «Devolución
  Saldo a Favor», en la sección de notas de crédito.

### §6 — La retención emitida duplica la base 0 % en la base de renta (2026-12-29)
- **Caso.** Dos proveedores reclamaron: una nota de venta de 9,90 salió con una base de 19,80, y una factura con base 0 %
  también salió inflada.
- **Causa:** `retencionesv2.component.ts` l.~321 suma `subtotal + subcero`, pero en los documentos de compra el
  `subtotal` ya incluye la base 0. En la liquidación emitida (03) no la incluye, y ahí la suma es correcta.
- Diseño y consulta R1, que lista las retenciones afectadas: `cxc/RETENCION-BASE-RENTA-DUPLICA-BASE-CERO.md` (espejo
  en saaFE). Prompt enviado a `lap-saa-2-fe` el 2026-12-29.
- Código: FE `4c10179e`, `ng build` OK, revisado por el árbitro.
- **R1 dio 6 falsos positivos**, todos anteriores al 2026-08-04, fecha en que entró la suma. Se escribió R2, que
  compara contra el subtotal del documento.
- EAR: prod-1229b (`C:\ears\Asoprep\prod-1229b\SaaEAR.ear`, SHA-256 `1693B60C…E2281EDE`). Es prod-1229 más FE
  `4c10179e`. **Desplegado por el usuario el 2026-12-29.**
- **R2 (corrida por el usuario el 2026-12-29), 21 filas:**
  - **2 retenciones infladas por el defecto**, las dos con base = subtotal + subcero: la 7439, del 2026-12-01 (0,06 de
    más), y la 7464, del 2026-12-22 (3,54 de más; base 354 sobre una factura de 177 toda al 0 %);
  - el resto es base repartida entre dos códigos (suman el subtotal) o base menor digitada a mano. Un proveedor
    retenido solo sobre la parte gravada aparece 6 veces. No es el defecto; lo revisa el contador;
  - la 7432 tiene estado 0.
- **El asiento de la ND a clientes** (`AsientoContableServiceImpl` l.~2154, con la misma suma) se revisó y **está
  bien**: la pantalla de emisión de la ND graba en `subtotal` solo la base gravada.

## Hallazgos

### H-2 — El valor del día de vacaciones cuenta días de meses sin base (2026-12-23, sin corregir)
- **Caso.** Un colaborador con sueldo de 2.000 tomó 4 días en diciembre de 2026 (solicitud #81). La novedad «Vacaciones
  pagadas» salió en 156,38, es decir 39,10 por día. Con el sueldo descontado (1.733,33), cobra 110,29 menos que su
  sueldo.
- **Datos (los corrió el usuario).**
  - De enero a julio, los meses están cerrados y tienen días en `ACMN` tipo 10 (12 y 30), pero **no tienen base de
    vacaciones** en `PVNM` tipo 3.
  - De agosto a noviembre, base 2.000 y 30 días.
  - Saldo migrado: 10,25 días pendientes a 49,4846 por día.
- **Causa** (`AcreditacionVacacionesServiceImpl.valorDiaVacaciones`).
  - La base sale de `PVNM` y los días salen de `ACMN`, con el mismo filtro de periodos. Pero los meses sin fila en
    `PVNM` aportan días y no aportan base.
  - Por eso la ventana da unos 26 por día (8.000 de base entre 300 días o más), en vez de 66,67. Ponderada con el
    saldo migrado, da unos 39.
  - El comentario del código cuida el caso contrario («una base sin sus días inflaría la tarifa»), pero no este.
- **Sin verificar:**
  - por qué de enero a julio no hay `PVNM` tipo 3;
  - el saldo exacto que había el día de aprobar. Con 14,25 días, el cálculo da unos 38,8, no exactamente 39,10.

### H-1 — Un cobro aprobado queda colgado si el préstamo se cancela antes de procesarlo (2026-12-18, sin corregir)
- **Caso.** Cobro 1228 ($1.44, 04-12) contra el préstamo 3576. El 08-12 un usuario de crédito cubrió el mismo
  saldo de la cuota 60 **con aportes** (PGPR 377847, evento 3261), y eso canceló el préstamo (PRSTIDST 3). Al
  procesar el cobro sale `ESTADO_NO_PERMITE ... estado 3 (terminal)`.
- **El rechazo es correcto:** procesarlo habría cobrado la cuota dos veces.
- **Defecto de proceso, sin verificar en el código.** El pago con aportes (y probablemente la precancelación) no
  avisa de que hay un `CBCR` aprobado sin procesar contra el mismo préstamo. Es de crd, que hoy lleva omen-saa-1.
  Avisarles requiere autorización del usuario.
- **Por qué costaba verlo.** El usuario veía al partícipe con un préstamo «vigente», pero era **otro**: el 8889, del
  17-11. El cobro apunta al préstamo de la línea (`CRD.DCBC.PRSTCDGO`), no al vigente del partícipe.
- **De paso:** `PRSTSLTT = 335.66` en el 3576 ya cancelado. El saldo total no se recalcula al cancelar, o el campo
  significa otra cosa. Sin investigar.
