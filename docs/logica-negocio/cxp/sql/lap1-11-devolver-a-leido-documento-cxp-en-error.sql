/* ============================================================================
   lap1-11  CORREGIR LA SERIE Y DEVOLVER A LEIDO EL DOCUMENTO CXP 1905 (ERROR)
   Equipo lap-saa-1 (laptop)  ·  2026-12-18  ·  modulo cxp
   ============================================================================

   ⚠️ ESTE MODIFICA DATOS: UNA fila de PGS.DCXP (DCXPCDGO = 1905).
   Seguro de correr de corrido: el UPDATE solo toca la fila si sigue exactamente
   como se verifico (estado 4, sin registro destino, serie 546).

   EL CASO
   -------
   Factura de un proveedor persona natural (su RUC esta en DCXPRCEM de la fila;
   no se copia aca a proposito). Quedo en estado 4 ERROR al bajar su XML del SRI:

     El XML descargado del SRI no coincide con el TXT:
     [{esperado=001-100-000000546, enXml=001-100-000000046, campo=serieComprobante}]

   QUIEN TIENE RAZON: LA CLAVE DE ACCESO
   -------------------------------------
   La clave (DCXPCLAC, 49 digitos) se lee por posiciones:

     1-8 fecha · 9-10 tipo · 11-23 RUC · 24 ambiente
     25-30 serie 001100 · 31-39 SECUENCIAL = 000000046 · 40-47 codigo · 48 emision · 49 DV

   El CONTROL 1 lo muestra calculado (columna SECUENCIAL_EN_CLAVE).

   La clave dice 046, igual que el XML autorizado. El que esta mal es el
   DCXPSRCM de la fila del TXT (546). Por eso NO alcanzaba con volver a subir el
   XML: la validacion (validarXmlContraDocumento, paso 4) compara la serie del
   XML contra DCXPSRCM, y fallaria igual con cualquier XML de esta clave.

   QUE HACE
   --------
     - DCXPSRCM  001-100-000000546 -> 001-100-000000046
     - DCXPESTD  4 ERROR -> 1 LEIDO (asi la pantalla ofrece "Subir XML")
     - DCXPOBSR  conserva la observacion vieja detras de una marca, como rastro

   Es seguro: en ERROR y sin DCXPIDBD el documento no tiene registro destino ni
   asiento; el registro nunca llego a grabarse.

   ⛔ ANTES DEL CAMBIO: mirar el CONTROL 2
   --------------------------------------
   Si devuelve filas, la factura 046 de este proveedor YA esta en otra fila de
   DCXP. En ese caso NO correr el UPDATE (comentarlo) y pasarme la salida: la
   1905 seria un duplicado y la salida correcta es "No aceptada", no recargarla.

   DESPUES DEL SCRIPT — desde la pantalla
   --------------------------------------
   En Gestion de Documentos, fila 1905 (ahora LEIDO): "Subir XML" con el XML de
   la factura 001-100-000000046, y luego "Registrar". Tambien sirve "Descargar
   XML del lote": con la serie corregida la descarga del SRI ya coincide.
   ============================================================================ */


/* ── CONTROL 1 · ANTES ─────────────────────────────────────────────────────
   Esperado: UNA fila, DCXPESTD = 4, DCXPIDBD nulo, DCXPSRCM = 001-100-000000546
   y SECUENCIAL_EN_CLAVE = 000000046. */
SELECT DCXPCDGO, DCXPESTD, DCXPCLAC, DCXPRCEM, DCXPSRCM, DCXPIMTT,
       SUBSTR(DCXPCLAC, 31, 9) AS SECUENCIAL_EN_CLAVE,
       DCXPPXML, DCXPIDBD, DCXPRSRI, DCXPOBSR
  FROM PGS.DCXP
 WHERE DCXPCDGO = 1905;


/* ── CONTROL 2 · ¿YA EXISTE LA FACTURA 046 DE ESTE PROVEEDOR? ──────────────
   Esperado: CERO filas. Si hay alguna, NO correr el cambio (ver cabecera). */
SELECT DCXPCDGO, DCXPESTD, DCXPCLAC, DCXPSRCM, DCXPIMTT, DCXPIDBD
  FROM PGS.DCXP
 WHERE DCXPRCEM = (SELECT d.DCXPRCEM FROM PGS.DCXP d WHERE d.DCXPCDGO = 1905)
   AND DCXPSRCM = '001-100-000000046'
   AND DCXPCDGO <> 1905;


/* ── CAMBIO ────────────────────────────────────────────────────────────────
   Solo actua sobre la fila tal como se verifico. Esperado: 1 fila. */
UPDATE PGS.DCXP
   SET DCXPSRCM = '001-100-000000046',
       DCXPESTD = 1,
       DCXPOBSR = SUBSTRB('[lap1-11 2026-12-18: serie corregida de 001-100-000000546 a 001-100-000000046 segun la clave de acceso; devuelto de ERROR a LEIDO] '
                          || DCXPOBSR, 1, 2000)
 WHERE DCXPCDGO = 1905
   AND DCXPESTD = 4
   AND DCXPIDBD IS NULL
   AND DCXPSRCM = '001-100-000000546'
   AND SUBSTR(DCXPCLAC, 31, 9) = '000000046';

COMMIT;


/* ── CONTROL 3 · DESPUES ───────────────────────────────────────────────────
   Esperado: DCXPESTD = 1, DCXPSRCM = 001-100-000000046 y la observacion
   empezando con "[lap1-11". */
SELECT DCXPCDGO, DCXPESTD, DCXPSRCM, DCXPIDBD, DCXPOBSR
  FROM PGS.DCXP
 WHERE DCXPCDGO = 1905;


/* ============================================================================
   REVERSO · COMENTADO
   -------------------
   Solo si todavia NO se subio el XML (sigue en 1). Despues de registrarlo, la
   factura ya existe con la serie 046 y volver atras no tiene sentido.

   -- UPDATE PGS.DCXP
   --    SET DCXPSRCM = '001-100-000000546',
   --        DCXPESTD = 4,
   --        DCXPOBSR = SUBSTRB(SUBSTR(DCXPOBSR, INSTR(DCXPOBSR, '] ') + 2), 1, 2000)
   --  WHERE DCXPCDGO = 1905
   --    AND DCXPESTD = 1
   --    AND DCXPSRCM = '001-100-000000046';
   -- COMMIT;
   ============================================================================ */
