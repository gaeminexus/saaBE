-- MEDICIÓN (c): capital de un préstamo en estado 8 por banda, al cierre y a hoy. SOLO LECTURA (SELECT).
-- DBeaver: sin &/DEFINE. Cambiar el número del préstamo en la CTE "par" (y la fecha de corte si se quiere otra).

-- ============ 0) Candidatos: préstamos en 8 con PLVN viva (declarada=1, liquidada=2) y capital pendiente ============
SELECT p.PRSTCDGO, p.PRDCCDGO, MIN(v.PLVNFCCR) AS CORTE_PLVN, COUNT(*) AS CUOTAS_PEND
  FROM CRD.PRST p
  JOIN CRD.PLVN v ON v.PRSTCDGO = p.PRSTCDGO AND v.PLVNESTD IN (1, 2)
  JOIN CRD.DTPR d ON d.PRSTCDGO = p.PRSTCDGO AND (d.DTPRESTD IS NULL OR d.DTPRESTD NOT IN (4, 7))
 WHERE p.PRSTIDST = 8
 GROUP BY p.PRSTCDGO, p.PRDCCDGO
 ORDER BY p.PRSTCDGO
 FETCH FIRST 10 ROWS ONLY;

-- ============ 1) Último cierre ejecutado (CRCTIDST: 1 preparada, 2 ejecutada, 3 reversada) ============
SELECT CRCTCDGO, CRCTFCCR, CRCTIDST FROM CRD.CRCT WHERE CRCTIDST = 2 ORDER BY CRCTFCCR DESC FETCH FIRST 3 ROWS ONLY;

-- ============ 2) Capital del préstamo por banda, reconstruido cuota a cuota con la regla del cierre ============
-- OJO: CRD.BDCC (lo que dejó el cierre) está agregado por producto+banda, NO tiene columna de préstamo. Por eso el
-- "saldo por banda del préstamo" no se lee del cierre: se reconstruye con la misma regla (vencimiento < corte =>
-- VENCIDO, dias = corte - vencimiento; si no, POR_VENCER, dias = vencimiento - corte; mínimo 1; bandas de 30 días
-- acumuladas por BNDPCNTD). Se corre una vez con la fecha del último cierre (columna CIERRE) y una con hoy (HOY).
WITH par AS (
  SELECT 0 AS PRST,                                   -- <<< NÚMERO DEL PRÉSTAMO EN 8
         DATE '2026-11-30' AS CORTE                   -- <<< CRCTFCCR del último cierre (paso 1); para "hoy": TRUNC(SYSDATE)
    FROM DUAL
),
cuo AS (
  SELECT d.DTPRCDGO, d.DTPRFCVN, p.PRDCCDGO,
         NVL(d.DTPRCPTL,0) - NVL((SELECT SUM(NVL(g.PGPRCPPG,0)) FROM CRD.PGPR g
                                   WHERE g.DTPRCDGO = d.DTPRCDGO AND (g.PGPRANUL IS NULL OR g.PGPRANUL = 0)),0) AS CAPITAL,
         CASE WHEN TRUNC(d.DTPRFCVN) < par.CORTE THEN 2 ELSE 1 END AS TIPO,
         GREATEST(1, ABS(TRUNC(d.DTPRFCVN) - par.CORTE)) AS DIAS
    FROM par
    JOIN CRD.PRST p ON p.PRSTCDGO = par.PRST
    JOIN CRD.DTPR d ON d.PRSTCDGO = p.PRSTCDGO
   WHERE (d.DTPRESTD IS NULL OR d.DTPRESTD NOT IN (4, 7))
),
rng AS (
  SELECT c.CBPRTPCR AS TIPO, c.PRDCCDGO, c.PJRQCDGO AS EMPR, b.BNDPNMRO, b.BNDPCDGO, b.PLNNCDGO,
         (SUM(NVL(b.BNDPCNTD,0)) OVER (PARTITION BY c.CBPRCDGO ORDER BY b.BNDPNMRO) - NVL(b.BNDPCNTD,0)) * 30 + 1 AS DIA_INI,
         CASE WHEN b.BNDPCNTD IS NULL THEN NULL
              ELSE SUM(NVL(b.BNDPCNTD,0)) OVER (PARTITION BY c.CBPRCDGO ORDER BY b.BNDPNMRO) * 30 END AS DIA_FIN
    FROM CRD.CBPR c JOIN CRD.BNDP b ON b.CBPRCDGO = c.CBPRCDGO
   WHERE c.CBPRESTD = 1 AND b.BNDPESTD = 1
     AND c.CBPRFCIN <= (SELECT CORTE FROM par) AND (c.CBPRFCFN IS NULL OR c.CBPRFCFN >= (SELECT CORTE FROM par))
)
SELECT r.BNDPNMRO AS BANDA, CASE cu.TIPO WHEN 2 THEN 'VENCIDO' ELSE 'POR VENCER' END AS TIPO_CARTERA,
       pc.PLNNCNTA AS CUENTA, ROUND(SUM(cu.CAPITAL),2) AS CAPITAL, COUNT(*) AS CUOTAS
  FROM cuo cu
  JOIN rng r ON r.TIPO = cu.TIPO AND r.PRDCCDGO = cu.PRDCCDGO
            AND cu.DIAS >= r.DIA_INI AND (r.DIA_FIN IS NULL OR cu.DIAS <= r.DIA_FIN)
  LEFT JOIN CNT.PLNN pc ON pc.PLNNCDGO = r.PLNNCDGO
 WHERE cu.CAPITAL > 0.005
 GROUP BY r.BNDPNMRO, cu.TIPO, pc.PLNNCNTA
 ORDER BY cu.TIPO DESC, r.BNDPNMRO;
-- Comparar la corrida con CORTE = fecha del cierre contra la de CORTE = TRUNC(SYSDATE): la diferencia por banda es el
-- desfase que el asiento de la sustitución (que bandea a "hoy") deja frente a lo que quedó en el cierre.
-- Cotejo opcional contra el cierre (agregado por producto): SELECT BDCCNMRO, BDCCTPCR, BDCCCPTL FROM CRD.BDCC
--  WHERE CRCTCDGO = <corrida del paso 1> AND PRDCCDGO = <producto del préstamo>;

-- ============ 3) Líneas NO banda que generaría la plantilla (quirografario con líneas: alterno 6, o 7 si el original es novado) ============
-- aux1 13 interés (HABER), 14 mora (HABER), 15 desgravamen (HABER); las bandas salen de CRD.BNDP (arriba). Cambiar el
-- alterno si el préstamo es prendario (11) o hipotecario (15, aux 11..14). Empresa: la PJRQCDGO del préstamo.
SELECT s.PLNSCDAL AS ALTERNO, d.DTPLAXL1 AS AUX1, d.DTPLMVMN AS MOVIMIENTO, pc.PLNNCNTA AS CUENTA, pc.PLNNNMBR AS NOMBRE_CUENTA
  FROM CNT.PLNS s
  JOIN CNT.DTPL d ON d.PLNSCDGO = s.PLNSCDGO
  LEFT JOIN CNT.PLNN pc ON pc.PLNNCDGO = d.PLNNCDGO
 WHERE s.PLNSCDAL IN (6, 7) AND d.DTPLAXL1 IN (13, 14, 15)
   -- (CRD.PRST no trae empresa: si hay más de una empresa, filtrar s.PJRQCDGO a mano)
 ORDER BY s.PLNSCDAL, d.DTPLAXL1;
-- Los valores de esas líneas son el desglose (interés, mora, desgravamen) que calcula el servicio: con la corrección de
-- hoy, el interés ya excluye las cuotas con vencimiento > MIN(PLVNFCCR). Para contrastarlo a mano:
SELECT ROUND(SUM(CASE WHEN TRUNC(d.DTPRFCVN) <= TRUNC(SYSDATE)
                       AND TRUNC(d.DTPRFCVN) <= (SELECT MIN(PLVNFCCR) FROM CRD.PLVN WHERE PRSTCDGO = d.PRSTCDGO AND PLVNESTD IN (1,2))
                      THEN NVL(d.DTPRINTR,0) ELSE 0 END),2) AS INTERES_NO_CONDONADO_BRUTO,
       ROUND(SUM(CASE WHEN TRUNC(d.DTPRFCVN) <= TRUNC(SYSDATE)
                       AND TRUNC(d.DTPRFCVN) >  (SELECT MIN(PLVNFCCR) FROM CRD.PLVN WHERE PRSTCDGO = d.PRSTCDGO AND PLVNESTD IN (1,2))
                      THEN NVL(d.DTPRINTR,0) ELSE 0 END),2) AS INTERES_CONDONADO_BRUTO
  FROM CRD.DTPR d
 WHERE d.PRSTCDGO = 0                                                  -- <<< mismo número del préstamo
   AND (d.DTPRESTD IS NULL OR d.DTPRESTD NOT IN (4, 7));
-- (bruto = DTPRINTR sin descontar pagos parciales; el saldo exacto lo da el motor de pago.)
