package com.moodz.ui.profile

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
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

    override fun onResume() {
        super.onResume()
        viewLifecycleOwner.lifecycleScope.launch {
            SamsungHealthManager.getInstance(requireContext()).checkPermissions()
        }
    }

    private fun setupSamsungHealthSection() {
        val healthManager = SamsungHealthManager.getInstance(requireContext())

        viewLifecycleOwner.lifecycleScope.launch {
            healthManager.connectionState.collectLatest { state ->
                updateSamsungStatus(state, healthManager)
            }
        }

        binding.btnConnectSamsung.setOnClickListener {
            val state = healthManager.connectionState.value

            if (!healthManager.isSamsungHealthInstalled()) {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Samsung Health não encontrado")
                    .setMessage("O app Samsung Health não está instalado neste dispositivo. Instale pela Galaxy Store e tente novamente.")
                    .setPositiveButton("OK", null)
                    .show()
                return@setOnClickListener
            }

            when (state) {
                ConnectionState.READY -> {
                    Snackbar.make(binding.root, "Samsung Health já está conectado ✓", Snackbar.LENGTH_SHORT).show()
                }
                ConnectionState.UNAVAILABLE -> {
                    val error = healthManager.lastError ?: "Desconhecido"
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle("Erro ao conectar")
                        .setMessage("O Samsung Health Data SDK retornou um erro.\n\nDetalhes: $error\n\nO app pode precisar ser registrado no Samsung Developer Portal.")
                        .setPositiveButton("OK", null)
                        .show()
                }
                ConnectionState.PERMISSIONS_NEEDED -> {
                    viewLifecycleOwner.lifecycleScope.launch {
                        binding.btnConnectSamsung.isEnabled = false
                        binding.btnConnectSamsung.text = "Aguarde..."

                        val granted = healthManager.requestPermissions(requireActivity())

                        if (granted) {
                            Snackbar.make(binding.root, "Samsung Health conectado!", Snackbar.LENGTH_SHORT).show()
                        } else {
                            val error = healthManager.lastError ?: "Permissão negada pelo usuário"
                            MaterialAlertDialogBuilder(requireContext())
                                .setTitle("Permissões não concedidas")
                                .setMessage("Não foi possível conectar ao Samsung Health.\n\nMotivo: $error\n\nSe o app não abre a tela de permissão, pode ser necessário registrar o app no Samsung Developer Portal (developer.samsung.com/health).")
                                .setPositiveButton("OK", null)
                                .show()
                        }
                    }
                }
            }
        }
    }

    private fun updateSamsungStatus(state: ConnectionState, healthManager: SamsungHealthManager) {
        val (statusText, btnText) = when (state) {
            ConnectionState.READY -> "Conectado ✓" to "Reconectar"
            ConnectionState.PERMISSIONS_NEEDED -> "Permissão necessária" to "Conectar"
            ConnectionState.UNAVAILABLE -> "Indisponível" to "Ver erro"
        }
        binding.tvSamsungStatus.text = "Samsung Health: $statusText"
        binding.btnConnectSamsung.text = btnText
        binding.btnConnectSamsung.isEnabled = true
        binding.tvLastSync.text = "Último sync: ${SyncManager(requireContext()).getLastSyncFormatted()}"
    }

    private fun setupLogout() {
        binding.btnLogout.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Sair")
                .setMessage("Deseja sair da sua conta?")
                .setPositiveButton("Sair") { _, _ ->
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
