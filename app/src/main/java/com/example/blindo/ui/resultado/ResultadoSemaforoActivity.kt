package com.example.blindo.ui.resultado

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.blindo.R
import com.example.blindo.data.repository.MockBlindoRepository
import com.example.blindo.data.session.EvidenciaStore
import com.example.blindo.databinding.ActivityResultadoBinding
import com.example.blindo.domain.DatosPermisoPdf
import com.example.blindo.domain.PermisoPdfGenerator
import com.example.blindo.ui.BlindoNotice
import com.example.blindo.ui.PdfPreviewDialogHelper
import com.example.blindo.ui.SignaturePadView
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Muestra el resultado final del semáforo (VERDE, AMARILLO o ROJO),
 * permite firmar digitalmente en pantalla, previsualizar/compartir el Permiso STPS en PDF y guardar en MySQL.
 */
class ResultadoSemaforoActivity : AppCompatActivity() {

    private lateinit var binding: ActivityResultadoBinding
    private var registroEnviado = false
    private var firmaSupervisorPath: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MockBlindoRepository.init(this)
        binding = ActivityResultadoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val estado = intent.getStringExtra("ESTADO") ?: "ROJO"
        val mensaje = intent.getStringExtra("MENSAJE") ?: ""
        val personalId = intent.getIntExtra("PERSONAL_ID", 0)
        val trabajador = intent.getStringExtra("TRABAJADOR") ?: ""
        val zona = intent.getStringExtra("ZONA") ?: ""
        val supervisor = intent.getStringExtra("SUPERVISOR") ?: "Supervisor SGC"
        val turno = intent.getStringExtra("TURNO") ?: ""
        val trabajoId = intent.getIntExtra("TRABAJO_ID", -1)
        val eppsNombres = intent.getStringArrayListExtra("EPPS_NOMBRES") ?: arrayListOf()
        val evidenciaPath = intent.getStringExtra("EVIDENCIA_PATH")

        var nombreTrabajo = "Trabajo no especificado"
        var normaTrabajo = "NOM-017-STPS"
        var riesgoTrabajo = "Medio"
        val folio = "PTW-${UUID.randomUUID().toString().take(6).uppercase()}"

        lifecycleScope.launch {
            val trabajo = MockBlindoRepository.getTrabajoPorId(trabajoId)
            nombreTrabajo = trabajo?.nombre ?: "Trabajo no especificado"
            normaTrabajo = trabajo?.norma ?: "NOM-017-STPS"
            riesgoTrabajo = trabajo?.riesgo ?: "Medio"
            binding.tvResumenTrabajo.text = nombreTrabajo
            binding.tvResumenNorma.text = "$normaTrabajo · Riesgo $riesgoTrabajo"
        }

        binding.tvResumenOperador.text = "Operador: $trabajador"
        binding.tvResumenSupervisor.text = "Supervisor: $supervisor"
        binding.tvResumenUbicacion.text = "Ubicación: $zona · $turno"

        configurarUiSegunEstado(estado, mensaje)

        binding.btnFirmarPermiso.setOnClickListener {
            mostrarDialogFirmaDigital(supervisor, folio)
        }

        binding.btnExportarPdf.setOnClickListener {
            val datosPdf = DatosPermisoPdf(
                folio = folio,
                estado = estado,
                trabajo = nombreTrabajo,
                norma = normaTrabajo,
                riesgo = riesgoTrabajo,
                operador = trabajador,
                supervisor = supervisor,
                zona = zona,
                turno = turno,
                diagnostico = mensaje,
                eppsVerificados = eppsNombres,
                evidenciaPath = evidenciaPath,
                firmaSupervisorPath = firmaSupervisorPath
            )
            generarYMostrarVistaPreviaPdf(datosPdf)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                lifecycleScope.launch {
                    enviarValidacionAlServidor(
                        personalId, trabajador, supervisor, turno, zona, trabajoId,
                        nombreTrabajo, estado, activa = false, notas = "Salida sin confirmar: $mensaje",
                        folio = folio, evidenciaPath = evidenciaPath, eppsNombres = eppsNombres
                    )
                    setResult(if (estado == "ROJO") Activity.RESULT_CANCELED else Activity.RESULT_OK)
                    finish()
                }
            }
        })

        binding.btnAccionSecundaria.setOnClickListener {
            binding.btnAccionSecundaria.isEnabled = false
            lifecycleScope.launch {
                val notaCierre = if (estado == "ROJO") "Bloqueo devuelto a corrección: $mensaje" else "Cancelado por supervisor: $mensaje"
                enviarValidacionAlServidor(
                    personalId, trabajador, supervisor, turno, zona, trabajoId,
                    nombreTrabajo, estado, activa = false, notas = notaCierre,
                    folio = folio, evidenciaPath = evidenciaPath, eppsNombres = eppsNombres
                )
                setResult(Activity.RESULT_CANCELED)
                finish()
            }
        }

        binding.btnAccionPrimaria.setOnClickListener {
            binding.btnAccionPrimaria.isEnabled = false
            lifecycleScope.launch {
                val iniciarEnPiso = (estado == "VERDE" || estado == "AMARILLO")
                val res = enviarValidacionAlServidor(
                    personalId, trabajador, supervisor, turno, zona, trabajoId,
                    nombreTrabajo, estado, activa = iniciarEnPiso, notas = mensaje,
                    folio = folio, evidenciaPath = evidenciaPath, eppsNombres = eppsNombres
                )
                res.onFailure { err ->
                    BlindoNotice.error(this@ResultadoSemaforoActivity, "No se pudo guardar", err.message ?: "Verifica tu conexión e intenta de nuevo.")
                }
                setResult(Activity.RESULT_OK)
                finish()
            }
        }
    }

    private suspend fun enviarValidacionAlServidor(
        personalId: Int,
        trabajador: String,
        supervisor: String,
        turno: String,
        zona: String,
        trabajoId: Int,
        nombreTrabajo: String,
        estado: String,
        activa: Boolean,
        notas: String,
        folio: String,
        evidenciaPath: String?,
        eppsNombres: List<String>
    ): Result<Unit> {
        if (registroEnviado) return Result.success(Unit)
        registroEnviado = true
        return MockBlindoRepository.registrarValidacionRemota(
            personalId = personalId,
            trabajador = trabajador,
            supervisor = supervisor,
            turno = turno,
            zona = zona,
            trabajoId = trabajoId,
            nombreTrabajo = nombreTrabajo,
            estado = estado,
            activa = activa,
            notas = notas
        ).onSuccess { ordenGuardada ->
            EvidenciaStore.guardar(
                context = this,
                validacionId = ordenGuardada.id,
                folio = folio,
                evidenciaPath = evidenciaPath,
                eppsVerificados = eppsNombres,
                firmaSupervisorPath = firmaSupervisorPath
            )
        }.map { Unit }
    }

    // Abre un lienzo táctil flotante para capturar la firma autógrafa del supervisor y guardarla en PNG
    private fun mostrarDialogFirmaDigital(supervisor: String, folio: String) {
        val dialog = Dialog(this, R.style.Theme_Blindo_Dialog)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val view = layoutInflater.inflate(R.layout.dialog_firma_digital, null)
        dialog.setContentView(view)

        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.CENTER)
            val widthPx = (resources.displayMetrics.widthPixels * 0.94f).toInt()
            setLayout(widthPx, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        view.findViewById<TextView>(R.id.tvFirmaSupervisorSub).text =
            "Supervisor: $supervisor"

        val pad = view.findViewById<SignaturePadView>(R.id.signaturePadView)
        val btnLimpiar = view.findViewById<MaterialButton>(R.id.btnLimpiarFirma)
        val btnGuardar = view.findViewById<MaterialButton>(R.id.btnGuardarFirma)
        val btnCancelar = view.findViewById<MaterialButton>(R.id.btnCancelarFirma)

        btnLimpiar.setOnClickListener { pad.limpiar() }
        btnCancelar.setOnClickListener { dialog.dismiss() }

        btnGuardar.setOnClickListener {
            if (!pad.tieneFirma()) {
                BlindoNotice.alerta(
                    this,
                    "Firma vacía",
                    "Traza tu firma en el recuadro blanco antes de guardar.",
                    window = dialog.window
                )
                return@setOnClickListener
            }

            val bmp = pad.exportarBitmapTransparente()
            if (bmp == null) {
                BlindoNotice.error(this, "No se pudo capturar", "Intenta trazar tu firma nuevamente.", window = dialog.window)
                return@setOnClickListener
            }

            lifecycleScope.launch {
                val savedPath = withContext(Dispatchers.IO) {
                    try {
                        val dir = File(filesDir, "firmas").apply { mkdirs() }
                        val outFile = File(dir, "firma_${folio}_${UUID.randomUUID().toString().take(4)}.png")
                        FileOutputStream(outFile).use { fos ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                        }
                        outFile.absolutePath
                    } catch (_: Exception) {
                        null
                    }
                }

                if (savedPath != null) {
                    firmaSupervisorPath = savedPath
                    val green = ContextCompat.getColor(this@ResultadoSemaforoActivity, R.color.status_green)
                    binding.ivPreviewFirma.setImageBitmap(bmp)
                    binding.ivPreviewFirma.visibility = View.VISIBLE
                    binding.tvEstadoFirma.text = "Firma digital capturada · Se incrustará en el PDF"
                    binding.tvEstadoFirma.setTextColor(green)
                    binding.cardFirmaDigital.strokeColor = green
                    binding.btnFirmarPermiso.text = "Cambiar"
                    dialog.dismiss()
                    BlindoNotice.exito(
                        this@ResultadoSemaforoActivity,
                        "Firma guardada",
                        "Tu firma digital ya aparecerá en el Permiso de Trabajo PDF."
                    )
                } else {
                    BlindoNotice.error(this@ResultadoSemaforoActivity, "Error al guardar", "No se pudo guardar la imagen de firma.", window = dialog.window)
                }
            }
        }

        dialog.show()
    }

    private fun generarYMostrarVistaPreviaPdf(datos: DatosPermisoPdf) {
        lifecycleScope.launch {
            val resultado = withContext(Dispatchers.IO) {
                try {
                    val file = PermisoPdfGenerator.generarPermisoPdf(this@ResultadoSemaforoActivity, datos)
                    val bitmap = PermisoPdfGenerator.renderizarPrimeraPagina(file)
                    Pair(file, bitmap)
                } catch (_: Exception) {
                    null
                }
            }

            if (resultado == null) {
                BlindoNotice.error(this@ResultadoSemaforoActivity, "No se pudo crear el PDF", "Intenta generar el permiso nuevamente.")
                return@launch
            }

            val (pdfFile, previewBitmap) = resultado
            if (previewBitmap == null) {
                BlindoNotice.error(this@ResultadoSemaforoActivity, "Vista previa no disponible", "No se pudo mostrar la hoja del permiso.")
                return@launch
            }
            PdfPreviewDialogHelper.mostrar(
                activity = this@ResultadoSemaforoActivity,
                titulo = "Permiso de Trabajo STPS",
                subtitulo = "Folio ${datos.folio} · Listo para auditoría STPS",
                bitmap = previewBitmap,
                textoBotonPrincipal = "Compartir / Guardar PDF"
            ) {
                PermisoPdfGenerator.compartirPdf(this@ResultadoSemaforoActivity, pdfFile)
            }
        }
    }

    private fun configurarUiSegunEstado(estado: String, mensaje: String) {
        binding.tvMensaje.text = mensaje

        when (estado) {
            "ROJO" -> {
                val red = ContextCompat.getColor(this, R.color.status_red)
                binding.rootView.setBackgroundResource(R.drawable.bg_resultado_red)
                binding.frameIconBadge.setBackgroundResource(R.drawable.bg_pill_red)
                binding.ivIcono.setImageResource(R.drawable.ic_block)
                binding.ivIcono.imageTintList = ColorStateList.valueOf(red)
                binding.tvTitulo.text = "Trabajo bloqueado"
                binding.btnAccionPrimaria.text = "Registrar bloqueo y salir"
                binding.btnAccionPrimaria.backgroundTintList = ColorStateList.valueOf(red)
                binding.btnAccionPrimaria.setTextColor(ContextCompat.getColor(this, R.color.white))
                binding.btnExportarPdf.text = "Ver reporte de bloqueo (PDF)"
                binding.btnAccionSecundaria.visibility = View.VISIBLE
                binding.btnAccionSecundaria.text = "Volver y corregir formulario"
            }
            "AMARILLO" -> {
                val yellow = ContextCompat.getColor(this, R.color.status_yellow)
                binding.rootView.setBackgroundResource(R.drawable.bg_resultado_yellow)
                binding.frameIconBadge.setBackgroundResource(R.drawable.bg_pill_yellow)
                binding.ivIcono.setImageResource(R.drawable.ic_warning_triangle)
                binding.ivIcono.imageTintList = ColorStateList.valueOf(yellow)
                binding.tvTitulo.text = "Precaución SGC"
                binding.btnAccionPrimaria.text = "Autorizar bajo supervisión"
                binding.btnAccionPrimaria.backgroundTintList = ColorStateList.valueOf(yellow)
                binding.btnAccionPrimaria.setTextColor(ContextCompat.getColor(this, R.color.industrial_bg))
                binding.btnExportarPdf.text = "Ver / Exportar Permiso STPS (PDF)"
                binding.btnAccionSecundaria.visibility = View.VISIBLE
                binding.btnAccionSecundaria.text = "Volver y corregir"
            }
            "VERDE" -> {
                val green = ContextCompat.getColor(this, R.color.status_green)
                binding.rootView.setBackgroundResource(R.drawable.bg_resultado_green)
                binding.frameIconBadge.setBackgroundResource(R.drawable.bg_pill_green)
                binding.ivIcono.setImageResource(R.drawable.ic_check_circle)
                binding.ivIcono.imageTintList = ColorStateList.valueOf(green)
                binding.tvTitulo.text = "Autorizado y blindado"
                binding.btnAccionPrimaria.text = "Iniciar orden en piso"
                binding.btnAccionPrimaria.backgroundTintList = ColorStateList.valueOf(green)
                binding.btnAccionPrimaria.setTextColor(ContextCompat.getColor(this, R.color.industrial_bg))
                binding.btnExportarPdf.text = "Ver / Exportar Permiso STPS (PDF)"
                binding.btnAccionSecundaria.visibility = View.GONE
            }
        }
    }
}
