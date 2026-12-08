package com.saa.ejb.cnt.flujo;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.ejb.cnt.estructura.ReglaB17Diciembre;
import com.saa.ejb.cnt.estructura.RenglonEstructura;

/**
 * Balance comparativo con el formato de ASOPREP (COMPARATIVO_01_2026_FORMATO.xlsx), C38. Clase pura.
 *
 * <p>Definicion CMP (semilla C38-01): un renglon por fila del formato; el codigo del renglon es el que se muestra en
 * la columna CODIGO y la formula (codigos del B17, normalmente "+codigo") da el valor de las columnas E (31-dic del
 * anio anterior) y G (mes). Nivel 0 = titulo sin valores. La columna H es el efecto en caja, con la regla del formato:
 * activo = E - G; pasivo y patrimonio = G - E (el grupo sale del primer termino de la formula y del rubro 250).
 *
 * <p>Regla de diciembre (D-214/D-215, la misma del B17, {@link ReglaB17Diciembre}): toda columna cuyo corte es 31 de diciembre
 * lleva el resultado (5 - 4) a 3403 (o 3404) y a los grupos 34 y 3, y la fila «5 - 4» queda en 0; H, I y los controles se
 * calculan con esos valores.
 */
public final class CalculadorComparativo {

	private static final BigDecimal TOLERANCIA = new BigDecimal("0.005");

	private CalculadorComparativo() {
	}

	/** Sin la regla de diciembre (ninguna columna es 31-dic). */
	public static void calcular(List<RenglonEstructura> renglones, Map<String, BigDecimal> actual,
			Map<String, BigDecimal> anterior, String grupoActivo, ResultadoComparativo r) {
		calcular(renglones, actual, anterior, grupoActivo, r, false, false);
	}

	/**
	 * @param reglaAnterior la columna E es un 31 de diciembre
	 * @param reglaActual la columna G es un 31 de diciembre
	 */
	public static void calcular(List<RenglonEstructura> renglones, Map<String, BigDecimal> actualEntrada,
			Map<String, BigDecimal> anteriorEntrada, String grupoActivo, ResultadoComparativo r, boolean reglaAnterior,
			boolean reglaActual) {
		Map<String, BigDecimal> actual = new HashMap<>(actualEntrada);
		Map<String, BigDecimal> anterior = new HashMap<>(anteriorEntrada);
		boolean cerosAnterior = false, cerosActual = false;
		if (reglaAnterior) {
			ReglaB17Diciembre.AjusteColumna a = ReglaB17Diciembre.aplicarAColumna(anterior, "E");
			cerosAnterior = a.aplicado;
			avisaSiNoSeAplico(r, a, "E");
		}
		if (reglaActual) {
			ReglaB17Diciembre.AjusteColumna a = ReglaB17Diciembre.aplicarAColumna(actual, "G");
			cerosActual = a.aplicado;
			avisaSiNoSeAplico(r, a, "G");
		}
		List<String> faltantes = new ArrayList<>();
		BigDecimal sumaEfecto = BigDecimal.ZERO;
		for (RenglonEstructura x : renglones) {
			LineaComparativo l = new LineaComparativo();
			l.setCodigo(x.getCodigo());
			l.setNombre(x.getNombre());
			l.setFila(x.getOrden());
			l.setFormula(x.getFormula());
			boolean conValores = !CalculadorFlujoIndirecto.esTitulo(x) && x.getFormula() != null && !x.getFormula().trim().isEmpty();
			l.setConValores(conValores);
			if (conValores) {
				List<Formula.Termino> t = Formula.terminos(x.getFormula());
				boolean activo = !t.isEmpty() && t.get(0).getCodigo().startsWith(grupoActivo);
				BigDecimal e = Formula.evaluar(x.getFormula(), anterior, faltantes);
				BigDecimal g = Formula.evaluar(x.getFormula(), actual, null);
				if (x.getCodigo() != null && ReglaB17Diciembre.FILA_RESULTADO.equals(x.getCodigo().trim())) {
					// el resultado ya esta en 3403/3404 de la columna: la fila 5 - 4 queda en 0
					e = cerosAnterior ? BigDecimal.ZERO : e;
					g = cerosActual ? BigDecimal.ZERO : g;
				}
				BigDecimal h = activo ? e.subtract(g) : g.subtract(e);
				l.setActivo(activo);
				l.setValorAnterior(ControlFlujo.r2(e));
				l.setValorActual(ControlFlujo.r2(g));
				l.setEfecto(ControlFlujo.r2(h));
				l.setFuente(h.abs().compareTo(TOLERANCIA) < 0 ? "" : h.signum() > 0 ? "(+)" : "(-)");
				sumaEfecto = sumaEfecto.add(h);
			}
			r.getLineas().add(l);
		}
		for (String f : faltantes) {
			r.getAdvertencias().add("El codigo " + f + " de la definicion CMP no esta en el B17: vale 0");
		}
		// Cada titulo = suma de las filas con valores que cuelgan de el (sin contar dos veces una fila hija de otra).
		for (LineaComparativo t : r.getLineas()) {
			if (t.isConValores() || !actual.containsKey(t.getCodigo())) {
				continue;
			}
			for (int col = 0; col < 2; col++) {
				Map<String, BigDecimal> m = col == 0 ? anterior : actual;
				BigDecimal suma = BigDecimal.ZERO;
				for (LineaComparativo l : r.getLineas()) {
					if (l.isConValores() && l.getCodigo().startsWith(t.getCodigo()) && !esHijaDeOtraFila(l, r.getLineas())) {
						BigDecimal v = col == 0 ? l.getValorAnterior() : l.getValorActual();
						// 3404 (perdida) viene en valor absoluto y resta en 34 y en 3 (34 = 3403 - 3404, como en el B17)
						suma = ReglaB17Diciembre.PERDIDA.equals(l.getCodigo().trim()) ? suma.subtract(v) : suma.add(v);
					}
				}
				BigDecimal esperado = m.get(t.getCodigo());
				r.getControles().add(ControlFlujo.de("COMPARATIVO", "Filas de " + t.getCodigo() + " " + t.getNombre()
						+ (col == 0 ? " (columna E)" : " (columna G)") + " = " + t.getCodigo() + " del B17", suma,
						esperado == null ? BigDecimal.ZERO : esperado,
						"si no cuadra, el B17 tiene saldo en un codigo que no esta en el formato", ControlFlujo.ADVERTENCIA));
			}
		}
		r.getControles().add(ControlFlujo.de("COMPARATIVO", "Suma de la columna H (efecto en caja de todas las filas) = 0",
				sumaEfecto, BigDecimal.ZERO, "la variacion de la caja (1101, 1102) compensa la del resto del balance"));
	}

	/** Si la regla no se pudo aplicar a una columna de diciembre, queda como advertencia y como control en ADVERTENCIA. */
	private static void avisaSiNoSeAplico(ResultadoComparativo r, ReglaB17Diciembre.AjusteColumna a, String columna) {
		if (a.advertencia == null) {
			return;
		}
		r.getAdvertencias().add(a.advertencia);
		r.getControles().add(ControlFlujo.de("COMPARATIVO", "Regla de diciembre (3403 = 5 - 4) aplicada en la columna " + columna,
				BigDecimal.ONE, BigDecimal.ZERO, a.advertencia, ControlFlujo.ADVERTENCIA));
	}

	private static boolean esHijaDeOtraFila(LineaComparativo l, List<LineaComparativo> todas) {
		for (LineaComparativo o : todas) {
			if (o != l && o.isConValores() && l.getCodigo().length() > o.getCodigo().length()
					&& l.getCodigo().startsWith(o.getCodigo())) {
				return true;
			}
		}
		return false;
	}
}
