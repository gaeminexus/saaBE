# Traspaso — equipo `lap-saa-2` (laptop GN-LIDE01), cierre 2026-12-29

Léelo primero. El detalle de cada frente está en `docs/logica-negocio/ESTADO-EQUIPO-LAP-2.md` (§1–§6 y los
hallazgos H-1 y H-2). Este archivo **no reemplaza** a `docs/equipos/saa-2.md`, que es el traspaso del equipo 2 de
la OMEN (`omen-saa-2`), otro equipo con el mismo número.

## Alcance

- Árbitro `lap-saa-2-arb`. Ejecutores `lap-saa-2-be` (solo saaBE) y `lap-saa-2-fe` (solo saaFE), despachados por
  SendMessage. El usuario autorizó el modo directo: el árbitro manda los prompts él mismo y hace commit y push a
  `main` al terminar cada arreglo.
- Módulos: **todo**. La lista de NO TOCAR **sigue sin definir**: preguntársela al usuario antes de repartir trabajo
  grande.
- Marcador de commit: `laptop2`. Solo el árbitro corre git. Los ejecutores nunca hacen add, commit ni push.
- Los EAR los arma el árbitro desde lo publicado y en el formato de `C:\ears\Asoprep\produccion`. Los despliega el
  usuario o el líder. Nota de despliegue: `docs/logica-negocio/DESPLIEGUE-EAR-PROD-1218-LAPTOP2.md` (lo más nuevo
  arriba), copiada como `LEEME.md` junto a cada EAR.

## Terminado y verificado (en main y desplegado)

- **EAR vigente: prod-1229b**, desplegado por el usuario el 2026-12-29.
  - Archivo `C:\ears\Asoprep\prod-1229b\SaaEAR.ear`, SHA-256 `1693B60C6F14170C47FE91E5B85FD72721712A76E7EBB6BB52F8C741E2281EDE`.
  - Es prod-1228 (de lap-saa-1: saaBE `34c3dc57`) más saaBE `b038ff42` más saaFE `4c10179e`.
  - **No lleva el D-325 de lap-saa-1** (`8e3f764b` y `83cb4a4e`, mora por tramos). Ese cambio ya está en main, pero
    necesita su script lap1-20 antes del EAR. **El próximo EAR que se arme desde main lo incluye:** coordinar con
    lap-saa-1 o partir de prod-1229b.
- **Valor del día de vacaciones (H-2)** y **vacaciones gozadas cerradas al sueldo**, con la propiedad
  `saa.rhh.vacacionesGozadasAlSueldo=true` encendida en producción (§4).
- **Pantalla de Vacaciones** (filtros y textos en los botones), Novedades y el aviso del periodo sin contar las
  anuladas (§4).

## Terminado pero sin verificar contra la base

- **NC de compra con un cargo que no se devuelve** (§5, `cxp/NC-COMPRA-CARGOS-NO-DEVUELTOS.md`, BE `b038ff42`,
  pruebas 16/0). Falta que contabilidad **vuelva a subir el XML** de la NC 001-004-000082614 (quedó en estado 4
  ERROR: «Registrar» no sirve) y revise el asiento: DEBE proveedor 6.853,00, HABER gasto 5.959,13 e IVA 893,87.
- **Base de renta de la retención sin duplicar la base 0 %** (§6, `cxc/RETENCION-BASE-RENTA-DUPLICA-BASE-CERO.md`,
  FE `4c10179e`). Falta emitir la retención de la nota de venta 001-001-000006767 (base esperada 9,90).
- Las vacaciones rehechas de dos colaboradores con la propiedad encendida: el usuario no confirmó todavía que sueldo
  más vacaciones da 700,00 y 2.200,00.

## A medias

Nada en código. Ningún ejecutor tiene trabajo abierto: los dos lo confirmaron al cierre.

## No empezado

- Cambiar la etiqueta «No · anulada» por «Anulada · no entra» en Novedades (ofrecido, sin respuesta).
- H-1: un cobro aprobado queda colgado si el préstamo se cancela antes de procesarlo. Es de crd; avisar a omen-saa-1
  requiere autorización.
- Spec del componente `retencionesv2` (nota de venta 9,9/9,9 → 9,9; liquidación 10/5 → 15). No hay spec hoy.

## Decisiones tomadas hablando

- **Vacaciones «cerradas al sueldo»:** la eligió el usuario, contra mi recomendación («el mayor de los dos»). Se
  registró la advertencia del art. 71 (1/24). La propiedad está apagada por defecto porque el producto es
  multicliente.
- **Anular la aprobación** de una solicitud de vacaciones la deja ANULADA: no se vuelve a aprobar, se crea una
  nueva. Es el botón ⊘, el quinto de la fila.
- **La acreditación de vacaciones** (Procesos → «Acreditar vacaciones») nunca se corre con un corte anterior a la
  última corrida. No usar «Revertir acreditación».
- **NC de compra:** manda la cabecera. Un cargo se detecta solo si hay un subconjunto exacto y único; si no, sigue
  el error. El proveedor confirmó por correo que su NC es correcta.
- **Retenciones:** en compras (01, 02, 04 y 05), el `subtotal` ya incluye la base 0. En la liquidación emitida (03)
  no la incluye. La pantalla decide por `idDocumento.codigo === '03'`.
- **El asiento de la ND a clientes** (`AsientoContableServiceImpl` l.~2154) se revisó y está bien. No tocarlo.
- **Devolución de un anticipo o de una NC por depósito del proveedor:** CXP → Pagos → «Devolución Saldo a Favor».
  Para consumir un anticipo en un gasto sin comprobante: Tesorería → Registro de egreso → «Pagar con el saldo de un
  anticipo».
- **EAR:** el `SaaFE.war` lleva el contenido de `dist/saaFE/browser/` en la **raíz**. prod-1223b salió con una
  carpeta `browser/` y daba Forbidden. Antes de entregar, comparar siempre la lista de archivos con la del EAR
  anterior.
- En los docs del repo nunca van nombres personales ni cédulas de partícipes o colaboradores.

## Roto, y cómo se nota

Nada conocido. Si la NC de Hispana vuelve a dar «difiere de la suma contabilizada», el cargo no cuadró exacto: el
mensaje ahora muestra el importeTotal del XML y la suma en su lugar.

## Pendiente del usuario

- **Bloqueante:**
  - volver a subir el XML de la NC 001-004-000082614 y revisar el asiento;
  - emitir la retención de la nota de venta (base 9,90);
  - anular en el SRI y emitir de nuevo las retenciones 001-001-000007464 (base 177,00) y 001-001-000007439 (base
    26,49), que salieron infladas por el defecto;
  - confirmar las vacaciones de diciembre (700,00 y 2.200,00);
  - el cierre de diciembre;
  - que el contador dé una identificación de hasta 13 caracteres para el cliente del exterior del ATS (§2).
- **Decidible:**
  - que el contador revise las 6 retenciones de un proveedor retenido solo sobre la parte gravada (R2, §6);
  - mandarle a la aseguradora los datos bancarios: su depósito va por «Devolución Saldo a Favor»;
  - avisar a lap-saa-1 y a omen-saa-1 que prod-1229b reemplaza a prod-1228 (requiere autorización);
  - que el contador apruebe por escrito «cerrado al sueldo»;
  - correr C3;
  - que el contador revise las solicitudes #21 y #41 y los finiquitos de 2026;
  - definir la lista NO TOCAR.
- **Sin prisa:** H-1 y los saldos de la migración de 2025 con valores bajos.

## Lo que reportaron los ejecutores al cierre (2026-12-29)

- **BE:** nada sin entregar; todo lo que reclamó está en `b038ff42` y `c49dcd0b`. No se verificó contra Oracle ni
  WildFly el asiento de la NC, la aprobación de vacaciones ni las JPQL del valor del día. No se vio qué botón
  ofrece el FE con un documento en estado 4.
- **FE:** nada sin entregar; su último archivo está en `4c10179e`. Ninguna pantalla se probó en el navegador. La
  suite de tests unitarios ya venía rota.
  - Limitaciones conocidas: `type="month"` no tiene selector en Firefox de escritorio; la protección de «Vacaciones
    pagadas» compara el concepto por nombre; el filtro de colaboradores de Vacaciones incluye inactivos; los PDF con
    títulos largos ahora se envuelven (por ejemplo `aportes-dash`).
- **Archivos sin seguimiento que no son del equipo** y se dejaron a propósito:
  - saaBE `docs/logica-negocio/ESTADO-EQUIPO-LAP-1.md` (modificado) y
    `docs/logica-negocio/seguridad/PROPUESTA-PERMISOS-BACKEND.md`;
  - saaFE `docs/seguridad/INVENTARIO-NIVELES-MATRIZ-FINANCIERA.md`.
