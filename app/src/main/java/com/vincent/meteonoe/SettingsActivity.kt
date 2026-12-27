package com.vincent.meteonoe

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView

class SettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
        }
        layout.addView(TextView(this).apply {
            text = "⛈️ Météo Noé (31410)"
            textSize = 24f
        })
        layout.addView(TextView(this).apply {
            text = "Widget installé ✔\n\n" +
                "Pour l'ajouter à votre écran d'accueil :\n" +
                "1. Appui long sur un espace vide du bureau\n" +
                "2. « Widgets » → Météo Noé → glissez le widget\n\n" +
                "Touchez le widget pour rafraîchir.\n" +
                "Alertes : orage, grêle, vent > 80 km/h, fortes pluies."
            textSize = 15f
            setPadding(0, 32, 0, 0)
        })
        setContentView(layout)
    }
}
