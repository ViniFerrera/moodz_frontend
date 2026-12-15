package com.moodz.ui.profile

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.moodz.data.local.TokenManager
import com.moodz.data.samsung.SamsungHealthManager
import com.moodz.data.samsung.SamsungHealthManager.ConnectionState
import com.moodz.databinding.FragmentProfileBinding
import com.moodz.domain.sync.SyncManager
import com.moodz.ui.login.LoginActivity
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupSamsungHealthSection()
        setupLogout()
    }

    private fun setupSamsungHealthSection() {
        val healthManager = SamsungHealthManager.getInstance(requireContext())

        // Observa estado da conexão em tempo real
        viewLifecycleOwner.lifecycleScope.launch {
            healthManager.connectionState.collectLatest { state ->
                updateSamsungStatus(state)
            }
        }

        binding.btnConnectSamsung.setOnClickListener {
            when (healthManager.connectionState.value) {
                ConnectionState.CONNECTED -> {
                    healthManager.disconnect()
                    Snackbar.make(binding.root, "Samsung Health desconectado", Snackbar.LENGTH_SHORT).show()
                }
                ConnectionState.UNAVAILABLE -> {
                    Snackbar.make(
                        binding.root,
                        "SDK não encontrado. Adicione o JAR em app/libs/ e recompile.",
                        Snackbar.LENGTH_LONG
                    ).show()
                }
                else -> {
                    healthManager.connect()
                }
            }
        }
    }

    private fun updateSamsungStatus(state: ConnectionState) {
        val (statusText, btnText) = when (state) {
            ConnectionState.CONNECTED -> "Conectado" to "Desconectar"
            ConnectionState.CONNECTING -> "Conectando..." to "Aguarde"
            ConnectionState.DISCONNECTED -> "Desconectado" to "Conectar"
            ConnectionState.UNAVAILABLE -> "SDK não instalado" to "Como instalar?"
            ConnectionState.FAILED -> "Falha na conexão" to "Tentar novamente"
        }
        binding.tvSamsungStatus.text = "Samsung Health: $statusText"
        binding.btnConnectSamsung.text = btnText
        binding.btnConnectSamsung.isEnabled = state != ConnectionState.CONNECTING

        binding.tvLastSync.text = "Último sync: ${SyncManager(requireContext()).getLastSyncFormatted()}"
    }

    private fun setupLogout() {
        binding.btnLogout.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Sair")
                .setMessage("Deseja sair da sua conta?")
                .setPositiveButton("Sair") { _, _ ->
                    SamsungHealthManager.getInstance(requireContext()).disconnect()
                    TokenManager(requireContext()).clearToken()
                    startActivity(Intent(requireContext(), LoginActivity::class.java))
                    requireActivity().finish()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
