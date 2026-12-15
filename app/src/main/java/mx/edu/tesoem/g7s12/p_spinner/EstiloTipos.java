package mx.edu.tesoem.g7s12.p_spinner;

import android.content.res.ColorStateList;
import android.view.View;

import com.google.android.material.chip.Chip;
import com.google.android.material.color.MaterialColors;

import java.text.Normalizer;
import java.util.Locale;

/**
 * MEJORA 4 (interfaz): colorea los Chips de tipo con ROLES del tema de Material 3,
 * sin escribir ningún color fijo (#RRGGBB).
 *
 * Cada tipo se asigna a un par «contenedor / contenido sobre el contenedor»
 * (por ejemplo colorTertiary + colorOnTertiary). Como esos roles
 * vienen del tema, con Material You cambian solos según el fondo de pantalla del
 * teléfono y siempre mantienen buen contraste entre el fondo y el texto del chip.
 */
public final class EstiloTipos {

    private EstiloTipos() {
    }

    /** Aplica fondo y color de texto al chip según el tipo («Fuego», «Agua»...). */
    public static void aplicar(Chip chip, String tipo) {
        int atributoFondo;
        int atributoTexto;

        switch (normalizar(tipo)) {
            case "fuego":
            case "lucha":
            case "roca":
            case "tierra":
                atributoFondo = com.google.android.material.R.attr.colorTertiary;
                atributoTexto = com.google.android.material.R.attr.colorOnTertiary;
                break;
            case "agua":
            case "hielo":
            case "volador":
            case "psiquico":
                atributoFondo = androidx.appcompat.R.attr.colorPrimary;
                atributoTexto = com.google.android.material.R.attr.colorOnPrimary;
                break;
            case "planta":
            case "bicho":
            case "normal":
            case "hada":
                atributoFondo = com.google.android.material.R.attr.colorSecondary;
                atributoTexto = com.google.android.material.R.attr.colorOnSecondary;
                break;
            case "veneno":
            case "fantasma":
            case "siniestro":
            case "dragon":
                atributoFondo = androidx.appcompat.R.attr.colorError;
                atributoTexto = com.google.android.material.R.attr.colorOnError;
                break;
            default: // electrico, acero y cualquier tipo no previsto
                atributoFondo = com.google.android.material.R.attr.colorSurfaceVariant;
                atributoTexto = com.google.android.material.R.attr.colorOnSurfaceVariant;
                break;
        }

        // Se leen del tema de la vista: así incluyen los colores dinámicos
        int fondo = MaterialColors.getColor((View) chip, atributoFondo);
        int texto = MaterialColors.getColor((View) chip, atributoTexto);

        chip.setChipBackgroundColor(ColorStateList.valueOf(fondo));
        chip.setTextColor(texto);
        chip.setChipStrokeWidth(0f); // sin borde: el color del contenedor basta
    }

    /** «Eléctrico» → «electrico», «Dragón» → «dragon». */
    private static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .trim();
    }
}
