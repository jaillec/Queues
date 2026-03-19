package com.example.queues

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.AdapterView
import android.view.View
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.RadioButton


class MainActivity : AppCompatActivity() {

    private val viewModel: QueuesViewModel by viewModels {
        QueuesViewModelFactory(applicationContext)
    }

    private val safLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        Log.e("APP", "Résultat SAF → $uri")

        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION

            try {
                contentResolver.takePersistableUriPermission(uri, flags)
                Log.e("APP", "Permission persistante accordée")
            } catch (e: Exception) {
                Log.e("APP", "Erreur permission persistante", e)
            }

            viewModel.saveRootUri(uri.toString())

            val folderUri = viewModel.ensureSuiviTrafficFolder()
            Log.e("APP", "Dossier SuiviTraffic = $folderUri")

            if (folderUri != null) {
                viewModel.ensureTodayQueuesFile(folderUri)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        Log.e("APP", "MainActivity démarrée")

        // SAF au premier lancement
        if (viewModel.rootUri == null) {
            Log.e("APP", "Aucun dossier choisi → lancement SAF")
            safLauncher.launch(null)
        } else {
            Log.e("APP", "Dossier déjà choisi : ${viewModel.rootUri}")
            val folderUri = viewModel.ensureSuiviTrafficFolder()
            if (folderUri != null) {
                viewModel.ensureTodayQueuesFile(folderUri)
            }
        }
        val txtLastLog = findViewById<TextView>(R.id.txtLastLog)

        // Boutons
        val btnStart = findViewById<Button>(R.id.btnStart)
        val btnNext = findViewById<Button>(R.id.btnNext)
        val btnEnd = findViewById<Button>(R.id.btnEnd)
        val btnExit = findViewById<Button>(R.id.btnExit)

        val spinnerObjet = findViewById<Spinner>(R.id.spinnerObjet)
        val editNewObjet = findViewById<EditText>(R.id.editNewObjet)
        val btnAddObjet = findViewById<Button>(R.id.btnAddObjet)

        val adapterObjets = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            viewModel.objetsMesure
        )
        adapterObjets.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerObjet.adapter = adapterObjets
// selection initiale
        spinnerObjet.setSelection(viewModel.objetsMesure.indexOf(viewModel.objetMesure))
// listener
        spinnerObjet.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                val choix = viewModel.objetsMesure[position]
                viewModel.onObjetSelectionne(choix)
            }
            override fun onNothingSelected(parent: AdapterView<*>) {}
        }
// ajout d un nouvel objet
        btnAddObjet.setOnClickListener {
            val nouveau = editNewObjet.text.toString().trim()
            if (nouveau.isNotEmpty()) {
                viewModel.ajouterObjet(nouveau)
                adapterObjets.notifyDataSetChanged()
                spinnerObjet.setSelection(viewModel.objetsMesure.indexOf(nouveau))
                editNewObjet.setText("")
            }
        }


        val radioGroup = findViewById<RadioGroup>(R.id.radioAppreciation)
        findViewById<RadioButton>(R.id.radioOK).isChecked = true

        radioGroup.setOnCheckedChangeListener { _, checkedId ->
            val choix = when (checkedId) {
                R.id.radioSuppr -> "Suppr"
                R.id.radioMoyen -> "Moyen"
                R.id.radioOK -> "OK"
                else -> "OK"
            }
            viewModel.onAppreciationChoisie(choix)
        }





//// declaraion du spinner d appreciation
//
//        val spinner = findViewById<Spinner>(R.id.spinnerAppreciation)
//
//// Liste des choix
//        val options = listOf("Suppr", "Moyen", "OK")
//
//// Adaptateur standard Android
//        val adapter = ArrayAdapter(
//            this,
//            android.R.layout.simple_spinner_item,
//            options
//        )
//        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
//        spinner.adapter = adapter
//
//// Suppr affiché par défaut
//        spinner.setSelection(0)
//
//// Envoi au ViewModel quand l’utilisateur change la sélection
//        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
//            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
//                val choix = options[position]
//                viewModel.onAppreciationChoisie(choix)
//            }
//
//            override fun onNothingSelected(parent: AdapterView<*>) {}
//        }

        // Fonction interne pour mettre à jour l'état des boutons
        fun updateButtons() {
            when (viewModel.etat) {
                QueuesViewModel.EtatSession.AVANT -> {
                    btnStart.isEnabled = true
                    btnNext.isEnabled = false
                    btnEnd.isEnabled = false
                    btnExit.isEnabled = true
                }

                QueuesViewModel.EtatSession.EN_COURS -> {
                    btnStart.isEnabled = false
                    btnNext.isEnabled = true
                    btnEnd.isEnabled = true
                    btnExit.isEnabled = true
                }

                QueuesViewModel.EtatSession.TERMINE -> {
                    btnStart.isEnabled = true
                    btnNext.isEnabled = false
                    btnEnd.isEnabled = false
                    btnExit.isEnabled = true
                }
            }
        }

        // Listeners
        btnStart.setOnClickListener {
            Log.e("APP", "Démarrer pressé")
            viewModel.onStart()
            updateButtons()
            txtLastLog.text = viewModel.dernierLog
        }

        btnNext.setOnClickListener {
            Log.e("APP", "Suite pressé")
            viewModel.onNext()
            updateButtons()
            txtLastLog.text = viewModel.dernierLog
        }

        btnEnd.setOnClickListener {
            Log.e("APP", "Fin pressé")
            viewModel.onEnd()
            updateButtons()
            txtLastLog.text = viewModel.dernierLog
        }

        btnExit.setOnClickListener {
            finish()
        }

        // État initial
        updateButtons()
    }
}
