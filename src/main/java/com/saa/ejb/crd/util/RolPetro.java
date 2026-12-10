package com.saa.ejb.crd.util;

import java.util.List;
import java.util.Objects;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.model.crd.Entidad;
import com.saa.rubros.Filiales;

/**
 * Rol Petro (CRD.ENTD.ENTDRLPC, {@code Entidad.rolPetroComercial}): lo entrega Petrocomercial y lo digita ASOPREP. Es el ÚNICO código Petro del sistema
 * (PRTCCDAL / Participe.codigoAlterno ya no se usa).
 * En ARCH el rol es técnico (9000000 + ENTDCDGO, lo graba la carga): ahí no se valida en la ficha.
 * Solo corre en los guardados por servicio (pantallas); las cargas Petro y los procesos batch escriben por el DAO y no pasan por acá.
 */
public final class RolPetro {

    public static final String ERR_ROL_PETRO_OBLIGATORIO = "ROL_PETRO_OBLIGATORIO";
    public static final String ERR_ROL_PETRO_DUPLICADO = "ROL_PETRO_DUPLICADO";

    private RolPetro() {
    }

    /** En la VALIDACIÓN de la ficha, Petrocomercial es SOLO filial == 1 (sin filial no exige el rol). La generación del archivo tiene su propio criterio. */
    public static boolean esFilialPetrocomercial(Long codigoFilial) {
        return codigoFilial != null && codigoFilial.longValue() == Filiales.PETROCOMERCIAL;
    }

    /**
     * Valida el rol al guardar la entidad y dice si CAMBIÓ (alta, o distinto del guardado). Solo valida cuando cambia, para no
     * bloquear la edición de otros datos de una entidad que ya trae un rol repetido o vacío de antes:
     * - Petrocomercial: el rol es obligatorio y mayor que 0 (en las otras filiales, p. ej. ARCH, no se exige);
     * - no puede tenerlo otra entidad.
     */
    public static boolean validar(Entidad entidad, EntidadDaoService entidadDaoService) throws Throwable {
        if (entidad == null) {
            return false;
        }
        Long codigoFilial = entidad.getFilial() != null ? entidad.getFilial().getCodigo() : null;
        if (!esFilialPetrocomercial(codigoFilial)) {
            return false; // ARCH: el rol es técnico (9000000 + ENTDCDGO, lo pone la carga); no se valida ni se copia en la ficha
        }
        Long rol = entidad.getRolPetroComercial();
        Long anterior = null;
        if (entidad.getCodigo() != null) {
            Entidad guardada = entidadDaoService.find(new Entidad(), entidad.getCodigo());
            anterior = guardada != null ? guardada.getRolPetroComercial() : null;
        }
        boolean cambia = entidad.getCodigo() == null || !Objects.equals(normalizado(rol), normalizado(anterior));
        if (!cambia) {
            return false;
        }
        if (rol == null || rol.longValue() <= 0L) {
            throw new IncomeException(ERR_ROL_PETRO_OBLIGATORIO + ": el rol Petro es obligatorio y debe ser mayor que 0 en la filial Petrocomercial"
                + " (lo entrega Petrocomercial)");
        }
        if (rol != null && rol.longValue() > 0L) {
            List<Entidad> otras = entidadDaoService.selectByCodigoPetro(rol);
            if (otras != null) {
                for (Entidad otra : otras) {
                    if (otra.getCodigo() != null && !otra.getCodigo().equals(entidad.getCodigo())) {
                        throw new IncomeException(ERR_ROL_PETRO_DUPLICADO + ": el rol Petro " + rol + " ya lo tiene otra entidad (" + otra.getCodigo() + ")");
                    }
                }
            }
        }
        return true;
    }

    private static Long normalizado(Long rol) {
        return rol == null || rol.longValue() <= 0L ? Long.valueOf(0L) : rol;
    }
}
