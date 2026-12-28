/* ============================================================================
   lap1-19  CONTROL DEL TXT DE PETRO DE ENERO 2027 POR PRESTAMO
   Equipo lap-saa-1 (laptop)  ·  2026-12-28  ·  modulo crd/petro
   ============================================================================

   SOLO LECTURA. No modifica nada.

   PARA QUE
   --------
   sql/02-enero-2027.sql (del cuadre) dice QUE CUOTAS cambian con el arreglo de
   prod-1228, pero compara dos formulas sobre la base: no mira el archivo. Esta
   consulta da, por prestamo afectado, el TOTAL que el TXT de enero corregido
   tiene que pedir (todas sus cuotas pendientes hasta el 31-ene-2027, con los
   pagos vigentes), para compararlo contra la linea del archivo generado.

   Misma seleccion de cuotas que 02-enero-2027.sql (que replica al generador).

   COMO COMPARAR
   -------------
   Generar el TXT de enero (sin enviarlo). Para cada prestamo de la salida:
     - la cuota (PH/PP/PQ/PE) del archivo  = TOTAL_SIN_SEGURO
     - el seguro de incendio (HS)          = SEGURO_INCENDIO   (solo PH/PP)
   Con el codigo viejo la cuota saldria por TOTAL_CODIGO_VIEJO.
   Diferencias de centavos por redondeo por cuota son normales.
   ============================================================================ */

WITH B AS (
  SELECT D.DTPRCDGO, P.PRSTCDGO, P.PRSTIDAS, R.PRDCCDPT,
         NVL(D.DTPRCPTL,0) C, NVL(D.DTPRINTR,0) I, NVL(D.DTPRMRAA,0) M,
         NVL(D.DTPRINVN,0) V, NVL(D.DTPRDSGR,0) G,
         CASE WHEN R.PRDCCDPT IN ('PH','PP') THEN NVL(D.DTPRVLSI,0) ELSE 0 END S
    FROM CRD.DTPR D
    JOIN CRD.PRST P ON P.PRSTCDGO = D.PRSTCDGO
    JOIN CRD.ENTD E ON E.ENTDCDGO = P.ENTDCDGO
    JOIN CRD.PRDC R ON R.PRDCCDGO = P.PRDCCDGO
   WHERE D.DTPRFCVN < DATE '2027-02-01'
     AND P.PRSTIDST IN (2, 11)
     AND (E.ENTDIDST = 1 OR (E.ENTDIDST IN (2,3,4,6,7) AND E.ENTDCBPP = 1))
     AND R.PRDCCDPT IS NOT NULL
     AND (D.DTPRESTD IS NULL OR D.DTPRESTD NOT IN (4, 7))
),
T AS (
  SELECT DTPRCDGO,
         SUM(NVL(PGPRCPPG,0)) C, SUM(NVL(PGPRINPG,0)) I, SUM(NVL(PGPRMRPG,0)) M,
         SUM(NVL(PGPRINVP,0)) V, SUM(NVL(PGPRDSGR,0)) G, SUM(NVL(PGPRVLSI,0)) S,
         SUM(DECODE(NVL(PGPRANUL,0),0,NVL(PGPRCPPG,0),0)) C0,
         SUM(DECODE(NVL(PGPRANUL,0),0,NVL(PGPRINPG,0),0)) I0,
         SUM(DECODE(NVL(PGPRANUL,0),0,NVL(PGPRMRPG,0),0)) M0,
         SUM(DECODE(NVL(PGPRANUL,0),0,NVL(PGPRINVP,0),0)) V0,
         SUM(DECODE(NVL(PGPRANUL,0),0,NVL(PGPRDSGR,0),0)) G0,
         SUM(DECODE(NVL(PGPRANUL,0),0,NVL(PGPRVLSI,0),0)) S0
    FROM CRD.PGPR
   WHERE DTPRCDGO IN (SELECT DTPRCDGO FROM B)
   GROUP BY DTPRCDGO
),
Z AS (
  SELECT B.PRSTIDAS, B.PRDCCDPT,
         ROUND(GREATEST(0,B.C-NVL(T.C,0)) + GREATEST(0,B.I-NVL(T.I,0)) + GREATEST(0,B.M-NVL(T.M,0))
             + GREATEST(0,B.V-NVL(T.V,0)) + GREATEST(0,B.G-NVL(T.G,0)), 2)          AS VIEJO_SIN_SEGURO,
         ROUND(GREATEST(0,B.S-NVL(T.S,0)), 2)                                        AS VIEJO_SEGURO,
         ROUND(GREATEST(0,B.C-NVL(T.C0,0)) + GREATEST(0,B.I-NVL(T.I0,0)) + GREATEST(0,B.M-NVL(T.M0,0))
             + GREATEST(0,B.V-NVL(T.V0,0)) + GREATEST(0,B.G-NVL(T.G0,0)), 2)        AS BIEN_SIN_SEGURO,
         ROUND(GREATEST(0,B.S-NVL(T.S0,0)), 2)                                       AS BIEN_SEGURO
    FROM B LEFT JOIN T ON T.DTPRCDGO = B.DTPRCDGO
)
SELECT PRSTIDAS                                             AS PRESTAMO,
       MAX(PRDCCDPT)                                        AS PRODUCTO,
       SUM(BIEN_SIN_SEGURO)                                 AS TOTAL_SIN_SEGURO,
       SUM(BIEN_SEGURO)                                     AS SEGURO_INCENDIO,
       SUM(VIEJO_SIN_SEGURO)                                AS TOTAL_CODIGO_VIEJO,
       SUM(VIEJO_SEGURO)                                    AS SEGURO_CODIGO_VIEJO,
       SUM(BIEN_SIN_SEGURO + BIEN_SEGURO)
         - SUM(VIEJO_SIN_SEGURO + VIEJO_SEGURO)             AS DIFERENCIA
  FROM Z
 GROUP BY PRSTIDAS
HAVING SUM(BIEN_SIN_SEGURO + BIEN_SEGURO) - SUM(VIEJO_SIN_SEGURO + VIEJO_SEGURO) > 0.01
 ORDER BY PRSTIDAS;
