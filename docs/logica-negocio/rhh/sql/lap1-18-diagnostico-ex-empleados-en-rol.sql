/* ============================================================================
   lap1-18  DIAGNOSTICO: EX EMPLEADOS QUE SALEN EN EL ROL DE PAGOS GENERAL
   Equipo lap-saa-1 (laptop)  ·  2026-12-18  ·  modulo rhh
   ============================================================================

   SOLO LECTURA. No modifica nada.

   EL RECLAMO
   ----------
   Contabilidad ve en el rol de pagos general (RPRT_ROLL_CNSL "Rol consolidado";
   el detallado RPRT_ROLL_DTLL usa el mismo criterio) a personas que ya no
   trabajan en ASOPREP.

   COMO ELIGE EL REPORTE A QUIEN MOSTRAR
   -------------------------------------
   Una fila por cada RHH.NMNA del periodo, SIN filtrar por NMNAESTD. No mira al
   empleado ni al contrato: si existe la nomina, sale.

   Por eso hay tres formas de que salga alguien que ya no trabaja:

     A. NOMINA EXCLUIDA (6) O ANULADA (5). excluirEmpleado deja la fila con
        ingresos/neto en 0, pero el reporte la imprime igual, y con sueldo,
        dias, aporte personal y patronal de la corrida anterior (esos campos
        no se ponen en 0). La cabecera del periodo SI las deja fuera
        (sumasByPeriodo), el reporte no.

     B. RESTO DE UNA CORRIDA ANTERIOR. El periodo se calculo cuando la persona
        todavia estaba activa; despues se ejecuto su salida (finiquito) y se
        recalculo. El recalculo ya no la incluye, pero tampoco borra su nomina
        vieja: queda en estado 2 y sale en el reporte (y suma en la cabecera;
        el calculo solo deja el aviso "el periodo tiene N nominas guardadas y
        esta corrida proceso M").

     C. SALIDA NO REGISTRADA EN EL SISTEMA. El motor solo deja de incluir a
        alguien cuando su contrato tiene fecha de terminacion (CNTEFCTR) o el
        empleado esta CESANTE (MPLDESTD = 4). Las dos cosas las hace "Ejecutar
        salida" del finiquito. Si la persona se fue y nadie ejecuto la salida
        (o se fue antes de que el sistema existiera y se cargo como activa), el
        motor la sigue calculando cada mes. Esto NO es un error del reporte.

   QUE CORRER
   ----------
   Las tres consultas, de corrido. Pasarme las salidas de la 1 y la 2. La 3 es
   para que contabilidad marque quienes ya no trabajan (caso C).
   ============================================================================ */


/* ── CONSULTA 1 · PERIODOS 2026: NOMINAS POR ESTADO ─────────────────────────
   Una fila por periodo. Si EXCLUIDAS + ANULADAS > 0, hay caso A.
   Si NOMINAS <> PRDNNMEM (empleados en cabecera), hay A o B. */
SELECT p.PRDNCDGO, p.PRDNANOO, p.PRDNMSEE, p.PRDNESTD,
       NVL(p.PRDNNMEM, 0)                              AS EMPLEADOS_CABECERA,
       COUNT(n.NMNACDGO)                               AS NOMINAS,
       SUM(CASE WHEN n.NMNAESTD = 6 THEN 1 ELSE 0 END) AS EXCLUIDAS,
       SUM(CASE WHEN n.NMNAESTD = 5 THEN 1 ELSE 0 END) AS ANULADAS
  FROM RHH.PRDN p
  LEFT JOIN RHH.NMNA n ON n.PRDNCDGO = p.PRDNCDGO
 WHERE p.PRDNANOO = 2026
 GROUP BY p.PRDNCDGO, p.PRDNANOO, p.PRDNMSEE, p.PRDNESTD, p.PRDNNMEM
 ORDER BY p.PRDNANOO, p.PRDNMSEE, p.PRDNCDGO;


/* ── CONSULTA 2 · LAS FILAS DEL REPORTE QUE NO DEBERIAN ESTAR (CASOS A y B) ──
   Solo trae las nominas que el motor, con los datos de HOY, no calcularia en
   ese periodo, o que estan EXCLUIDAS/ANULADAS. El criterio del motor es el de
   ContratoEmpleadoDaoServiceImpl.selectActivosEnPeriodo, copiado aca:
     contrato vigente en el periodo, y
       - sin fecha de terminacion y empleado no CESANTE, o
       - con fecha de terminacion POSTERIOR al fin del periodo
         (el mes de la salida lo paga el finiquito, no la nomina).
   Esperado si todo esta bien: CERO filas. */
SELECT p.PRDNANOO, p.PRDNMSEE, n.PRDNCDGO, n.NMNACDGO, n.NMNAESTD, n.NMNAFCHR,
       e.MPLDCDGO, e.MPLDESTD, c.CNTECDGO, c.CNTEESTD,
       c.CNTEFCHI, c.CNTEFCHF, c.CNTEFCTR,
       NVL(n.NMNANETO, 0) AS NETO_EN_REPORTE,
       CASE
         WHEN n.NMNAESTD = 6 THEN 'A: EXCLUIDA, el reporte no filtra estado'
         WHEN n.NMNAESTD = 5 THEN 'A: ANULADA, el reporte no filtra estado'
         ELSE 'B: resto de una corrida anterior, el motor hoy no la calcula'
       END AS CAUSA
  FROM RHH.NMNA n
  JOIN RHH.PRDN p ON p.PRDNCDGO = n.PRDNCDGO
  JOIN RHH.MPLD e ON e.MPLDCDGO = n.MPLDCDGO
  JOIN RHH.CNTE c ON c.CNTECDGO = n.CNTECDGO
 WHERE p.PRDNANOO = 2026
   AND (   n.NMNAESTD IN (5, 6)
        OR NOT (    c.CNTEFCHI <= p.PRDNFCHF
                AND (c.CNTEFCHF IS NULL OR c.CNTEFCHF >= p.PRDNFCHI)
                AND (   (c.CNTEFCTR IS NULL AND NVL(e.MPLDESTD, 0) <> 4)
                     OR (c.CNTEFCTR IS NOT NULL AND c.CNTEFCTR > p.PRDNFCHF))))
 ORDER BY p.PRDNANOO, p.PRDNMSEE, e.MPLDCDGO;


/* ── CONSULTA 3 · QUIENES ENTRAN EN EL ULTIMO PERIODO (CASO C) ──────────────
   Todos los de la ultima nomina de 2026, con su estado y su contrato. Para
   que contabilidad marque a los que ya no trabajan: si alguno aparece aqui con
   MPLDESTD = 1 y CNTEFCTR vacio, su salida nunca se ejecuto en el sistema. */
SELECT p.PRDNANOO, p.PRDNMSEE, e.MPLDIDNT,
       e.MPLDAPLL || ' ' || e.MPLDNMBR AS EMPLEADO,
       e.MPLDESTD, c.CNTEESTD, c.CNTEFCHI, c.CNTEFCHF, c.CNTEFCTR,
       n.NMNAESTD, NVL(n.NMNANETO, 0) AS NETO
  FROM RHH.NMNA n
  JOIN RHH.PRDN p ON p.PRDNCDGO = n.PRDNCDGO
  JOIN RHH.MPLD e ON e.MPLDCDGO = n.MPLDCDGO
  JOIN RHH.CNTE c ON c.CNTECDGO = n.CNTECDGO
 WHERE n.PRDNCDGO = (SELECT MAX(p2.PRDNCDGO) KEEP (DENSE_RANK LAST ORDER BY p2.PRDNANOO, p2.PRDNMSEE)
                       FROM RHH.PRDN p2
                      WHERE p2.PRDNANOO = 2026)
 ORDER BY e.MPLDAPLL, e.MPLDNMBR;
