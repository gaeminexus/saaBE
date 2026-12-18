/* ============================================================================
   lap1-11  DEVOLVER A LEIDO UN DOCUMENTO CXP EN ERROR PARA VOLVER A SUBIR SU XML
   Equipo lap-saa-1 (laptop)  ·  2026-12-18  ·  modulo cxp
   ============================================================================

   ⚠️ ESTE MODIFICA DATOS: UNA fila de PGS.DCXP (DCXPCDGO = 1905).
   Seguro de correr de corrido: el UPDATE solo toca la fila si sigue en las
   mismas condiciones que se verificaron (estado 4 y sin registro destino).

   EL CASO
   -------
   El documento 1905 (factura, RUC 0914298443001, serie 001-100-000000546) quedo
   en estado 4 ERROR al bajar su XML del SRI, con la observacion "El XML
   descargado del SRI no coincide con el TXT". La pantalla Gestion de
   Documentos no ofrece ninguna accion para el estado 4 (gestion-documentos
   .component.html: "Subir XML" solo en 1 y 6), asi que no hay forma de volver a
   subirle el XML.

   El backend NO impide la subida en estado 4: cargarXmlDocumento solo rechaza
   el estado 8. El bloqueo es solo de la pantalla. Devolverlo a 1 LEIDO hace que
   aparezca el boton "Subir XML". El arreglo permanente (boton tambien en
   estado 4) va por el frontend.

   POR QUE ES SEGURO
   -----------------
   Un documento en ERROR sin DCXPIDBD no tiene registro destino (FCTC/NTCC/...)
   ni asiento: el registro nunca llego a grabarse. Pasarlo a LEIDO no deja nada
   huerfano. Si el CONTROL 1 muestra DCXPIDBD con valor, NO correr el UPDATE
   (no hara nada por su WHERE, pero avisame: es otro caso).

   ⛔ DESPUES DEL SCRIPT — dos avisos para quien opera la pantalla
   ---------------------------------------------------------------
     1. Subir el XML A MANO con "Subir XML" en la fila 1905. NO usar antes
        "Descargar XML del lote" sobre esa carga: el documento no tiene XML, el
        lote lo volveria a bajar del SRI, se compararia igual contra el TXT y
        volveria a quedar en ERROR.
     2. Si el XML que suben tampoco coincide con el TXT, el sistema muestra un
        dialogo con el campo que difiere (clave, RUC, serie o total) y el
        documento se queda en LEIDO. Eso no es una falla del arreglo: es que la
        fila del TXT y el comprobante no son el mismo. Pasenme ese dialogo.

   La observacion vieja NO se borra: se conserva detras de una marca, para que
   quede el rastro de por que estuvo en ERROR.
   ============================================================================ */


/* ── CONTROL 1 · ANTES ─────────────────────────────────────────────────────
   Esperado: UNA fila, DCXPESTD = 4, DCXPIDBD nulo.
   DCXPOBSR trae el detalle completo de la diferencia: guardar esta salida. */
SELECT DCXPCDGO, DCXPESTD, DCXPCLAC, DCXPRCEM, DCXPSRCM, DCXPIMTT,
       DCXPPXML, DCXPIDBD, DCXPRSRI, DCXPMSRI, DCXPOBSR
  FROM PGS.DCXP
 WHERE DCXPCDGO = 1905;


/* ── CAMBIO ────────────────────────────────────────────────────────────────
   Solo actua si sigue en ERROR y sin registro destino. Esperado: 1 fila. */
UPDATE PGS.DCXP
   SET DCXPESTD = 1,
       DCXPOBSR = SUBSTRB('[lap1-11 2026-12-18: devuelto de ERROR a LEIDO para volver a subir el XML] '
                          || DCXPOBSR, 1, 2000)
 WHERE DCXPCDGO = 1905
   AND DCXPESTD = 4
   AND DCXPIDBD IS NULL;

COMMIT;


/* ── CONTROL 2 · DESPUES ───────────────────────────────────────────────────
   Esperado: DCXPESTD = 1 y la observacion empezando con "[lap1-11". */
SELECT DCXPCDGO, DCXPESTD, DCXPIDBD, DCXPOBSR
  FROM PGS.DCXP
 WHERE DCXPCDGO = 1905;


/* ============================================================================
   REVERSO · COMENTADO
   -------------------
   Solo si todavia NO se subio el XML (sigue en 1). Despues de subirlo, el
   documento ya avanzo a 2 y volver a 4 no tiene sentido.

   -- UPDATE PGS.DCXP
   --    SET DCXPESTD = 4,
   --        DCXPOBSR = SUBSTRB(REPLACE(DCXPOBSR,
   --                   '[lap1-11 2026-12-18: devuelto de ERROR a LEIDO para volver a subir el XML] ', ''), 1, 2000)
   --  WHERE DCXPCDGO = 1905
   --    AND DCXPESTD = 1;
   -- COMMIT;
   ============================================================================ */
