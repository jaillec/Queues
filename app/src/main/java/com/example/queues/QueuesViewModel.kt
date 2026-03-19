package com.example.queues

import android.content.Context
import android.net.Uri
import android.util.Log

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import java.io.OutputStreamWriter
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import androidx.documentfile.provider.DocumentFile



class QueuesViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(QueuesViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return QueuesViewModel(context.applicationContext) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

class QueuesViewModel(private val appContext: Context) : ViewModel() {

    enum class EtatSession {
        AVANT,
        EN_COURS,
        TERMINE
    }
    var objetsMesure = mutableListOf<String>()
    var objetMesure: String = ""
    var appreciation: String = "OK"


    var etat: EtatSession = EtatSession.AVANT
        private set



    fun demarrer() {
        etat = EtatSession.EN_COURS
    }

    fun suite() {
        etat = EtatSession.EN_COURS
    }

    fun fin() {
        etat = EtatSession.TERMINE
    }



    var dernierLog: String = ""
        private set

    // URI racine choisie via SAF
    var rootUri: String? = null

        private set

    // Variables internes
    private var compteur = 0
    private var sequence = 0
    private var lastEventTime: Long = 0L
    private var startEventTime: Long = 0L


    fun onAppreciationChoisie(app: String) {
        appreciation = app
        appendEvent("APPRECIATION")
    }



    init {
        val prefs = appContext.getSharedPreferences("queues_prefs", Context.MODE_PRIVATE)
        rootUri = prefs.getString("rootUri", null)
        Log.e("APP", "rootUri chargée = $rootUri")

val saved = prefs.getStringSet("objets_mesure", emptySet()) ?: emptySet()
        objetsMesure = saved.toMutableList()

        if (objetsMesure.isEmpty()) {
            objetsMesure.add("Dépassement plot vers Parmain au 14-18 rue de Parmain")
            objetsMesure.add("Dépassement plot vers Nesles plot au 28 rue de Parmain")
            objetsMesure.add("Mesure en vitesse libre vers Nelses")
            objetsMesure.add("Mesure en vitesse libre vers Parmain")
            objetsMesure.add("Vidage complet queues de de Chateau Perdu")
            objetsMesure.add("Vidage lancé depuis sente à l âne")
            objetsMesure.add("Vidage départ arrête depuis sente à l âne")

        }

        objetMesure = objetsMesure.first()
        Log.e("APP", "objets chargés")

    }


    private fun saveObjets() {
        val prefs = appContext.getSharedPreferences("queues_prefs", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("objets_mesure", objetsMesure.toSet()).apply()
    }



    fun ajouterObjet(nouveau: String) {
        if (nouveau.isBlank()) return

        if (!objetsMesure.contains(nouveau)) {
            objetsMesure.add(nouveau)
            saveObjets()
        }

        objetMesure = nouveau
        appreciation = "OK"
        appendEvent("OBJET")
    }
    fun onObjetSelectionne(objet: String) {
        objetMesure = objet
        appreciation = "OK"
        appendEvent("OBJET")
    }


    fun saveRootUri(uri: String) {
        Log.e("APP", "Sauvegarde rootUri = $uri")
        rootUri = uri
        val prefs = appContext.getSharedPreferences("queues_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("rootUri", uri).apply()
    }

    // ---------------------------------------------------------
    //  SAF : dossier SuiviTraffic
    // ---------------------------------------------------------
    fun ensureSuiviTrafficFolder(): Uri? {
        val uriString = rootUri ?: return null
        val treeUri = Uri.parse(uriString)

        val pickedDir = DocumentFile.fromTreeUri(appContext, treeUri)
            ?: return null

        // Cas 1 : l'utilisateur a choisi directement le dossier SuiviTraffic
        if (pickedDir.name == "SuiviTraffic") {
            Log.e("APP", "Le dossier choisi EST déjà SuiviTraffic → ${pickedDir.uri}")
            return pickedDir.uri
        }

        Log.e("APP", "Recherche dossier SuiviTraffic dans $treeUri")

        // Cas 2 : SuiviTraffic existe à l'intérieur
        val existing = pickedDir.listFiles().firstOrNull {
            it.name == "SuiviTraffic" && it.isDirectory
        }

        if (existing != null) {
            Log.e("APP", "Dossier SuiviTraffic trouvé → ${existing.uri}")
            return existing.uri
        }

        // Cas 3 : création
        Log.e("APP", "Dossier SuiviTraffic absent → création")
        val created = pickedDir.createDirectory("SuiviTraffic")

        if (created == null) {
            Log.e("APP", "ÉCHEC création dossier SuiviTraffic")
        }

        return created?.uri
    }

    // ---------------------------------------------------------
    //  Fichier du jour QLOGMMDD.csv
    // ---------------------------------------------------------
    private fun getTodayFileName(): String {
        val now = LocalDate.now()
        val month = "%02d".format(now.monthValue)
        val day = "%02d".format(now.dayOfMonth)
        val name = "QLOG${month}${day}.csv"
        Log.e("APP", "Nom du fichier du jour = $name")
        return name
    }

    fun ensureTodayQueuesFile(folderUri: Uri) {
        val resolver = appContext.contentResolver
        val folder = DocumentFile.fromTreeUri(appContext, folderUri) ?: return
        val fileName = getTodayFileName()

        Log.e("APP", "Vérification existence fichier $fileName")

        val existing = folder.listFiles().firstOrNull { it.name == fileName }
        if (existing != null) {
            Log.e("APP", "Fichier déjà présent → OK")
            return
        }

        Log.e("APP", "Fichier absent → création")

        val file = folder.createFile("text/csv", fileName) ?: return

        resolver.openOutputStream(file.uri, "w")?.use { out ->
            // BOM UTF‑8
            out.write(0xEF)
            out.write(0xBB)
            out.write(0xBF)

            val writer = OutputStreamWriter(out, Charsets.UTF_8)
            val header = "heure;evenement;compteur;sequence;heure_excel;delta;cumul;objet;appreciation\n"

            //writer.write("Horodatage;Evenement;Compteur;Sequence;Delta;Cumul\n")
            writer.write(header)

            writer.flush()

            Log.e("APP", "En‑tête écrit dans $fileName")
        }
    }

    private fun findTodayFile(folderUri: Uri): DocumentFile? {
        val folder = DocumentFile.fromTreeUri(appContext, folderUri) ?: return null
        val fileName = getTodayFileName()
        return folder.listFiles().firstOrNull { it.name == fileName }
    }



//    private fun saveObjets() {
//        val prefs = appContext.getSharedPreferences("queues_prefs", Context.MODE_PRIVATE)
//        prefs.edit().putStringSet("objets_mesure", objetsMesure.toSet()).apply()
//    }




    // ---------------------------------------------------------
    //  Horodatage / delta / cumul
    // ---------------------------------------------------------
    private fun getTimestamp(): String {
        val now = LocalTime.now()
        val millis = now.nano / 1_000_000
        val tenth = millis / 100
        val base = now.format(DateTimeFormatter.ofPattern("HH:mm:ss"))
        return "$base.$tenth"
    }

    private fun computeDelta(): String {
        val now = System.currentTimeMillis()
        return if (lastEventTime == 0L) {
            lastEventTime = now
            "0"
        } else {
            val diff = now - lastEventTime
            lastEventTime = now
            String.format("%.1f", diff / 1000.0)
        }
    }

    private fun computeCumul(): String {
        if (startEventTime == 0L) return "0"
        val now = System.currentTimeMillis()
        val diff = now - startEventTime
        return String.format("%.1f", diff / 1000.0)
    }

    private fun sequenceToExcelTime(seq: Int): String {
        val hours = seq / 3600
        val minutes = (seq % 3600) / 60
        val seconds = seq % 60
        return "%02d:%02d:%02d".format(hours, minutes, seconds)
    }

    // ---------------------------------------------------------
    //  Écriture d’un événement
    // ---------------------------------------------------------
    private fun appendEvent(event: String) {
        Log.e("WRITE", "appendEvent() appelé avec event=$event")

        val root = rootUri ?: return
        val folderUri = ensureSuiviTrafficFolder() ?: return
        ensureTodayQueuesFile(folderUri)

        val file = findTodayFile(folderUri) ?: return

        val timestamp = getTimestamp()
        val delta = computeDelta()
        val cumul = computeCumul()

        //val line = "$timestamp;$event;$compteur;$sequence;$delta;$cumul\n"
        //val line = "$timestamp;$event;$compteur;$sequence;$delta;$cumul;$objetMesure;$appreciation\n"
        val heureExcel = sequenceToExcelTime(sequence)
        val line = "$timestamp;$event;$compteur;$sequence;$heureExcel;$delta;$cumul;$objetMesure;$appreciation\n"


        Log.e("APP", "Écriture → $line")
        dernierLog = line

        appContext.contentResolver.openOutputStream(file.uri, "wa")?.use { out ->
            val writer = OutputStreamWriter(out, Charsets.UTF_8)
            writer.write(line)
            writer.flush()
        }
    }

    // ---------------------------------------------------------
    //  Logique Démarrer / Suite / Fin
    // ---------------------------------------------------------
    fun onStart() {
        demarrer()
        compteur = 1
        sequence = LocalTime.now().toSecondOfDay()
        startEventTime = System.currentTimeMillis()
        lastEventTime = 0L
        appreciation = "OK"

        //etat = EtatSession.EN_COURS
        Log.e("APP", "Démarrer → compteur=$compteur sequence=$sequence")

        appendEvent("DEMARRER")
    }

    fun onNext() {

        if (compteur <= 0) return
        compteur++
        suite()
        Log.e("APP", "Suite → compteur=$compteur sequence=$sequence")

        appendEvent("SUITE")
    }

    fun onEnd() {
        fin()
        if (compteur > 0) {
            Log.e("APP", "Fin → compteur=$compteur sequence=$sequence")
            appendEvent("FIN")
        }

        compteur = 0
        sequence = 0
        lastEventTime = 0L
        startEventTime = 0L
        appreciation = ""


        Log.e("APP", "Fin → remise à zéro")
    }
}
