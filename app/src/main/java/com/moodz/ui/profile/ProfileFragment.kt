package com.moodz.ui.profile

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.moodz.data.health.HealthConnectManager
import com.moodz.data.health.HealthConnectManager.Availability
import com.moodz.data.local.TokenManager
import com.moodz.databinding.FragmentProfileBinding
import com.moodz.domain.sync.SyncManager
import com.moodz.ui.login.LoginActivity
import kotlinx.coroutines.launch

class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val healthManager by lazy { HealthConnectManager.getInstance(requireContext()) }

    // Launcher de permissões do Health Connect
    private val permissionLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        if (granted.containsAll(healthManager.permissions)) {
            Snackbar.make(binding.root, "Health Connect conectado! ✓", Snackbar.LENGTH_SHORT).show()
        } else {
            Snackbar.make(binding.root, "Algumas permissões não foram concedidas", Snackbar.LENGTH_LONG).show()
        }
        refreshStatus()
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnConnectSamsung.setOnClickListener { onConnectClick() }
        setupLogout()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun onConnectClick() {
        when (healthManager.availability()) {
            Availability.NOT_SUPPORTED -> {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Health Connect não disponível")
                    .setMessage("Seu dispositivo não suporta o Health Connect. Ele requer Android 8 ou superior.")
                    .setPositiveButton("OK", null)
                    .show()
            }
            Availability.UPDATE_REQUIRED -> {
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Instalar Health Connect")
                    .setMessage("O app Health Connect precisa ser instalado/atualizado pela Play Store. Depois, abra o Samsung Health → Configurações → Health Connect e permita a sincronização.")
                    .setPositiveButton("Abrir Play Store") { _, _ -> openPlayStore() }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
            Availability.INSTALLED -> {
                lifecycleScope.launch {
                    if (healthManager.hasAllPermissions()) {
                        Snackbar.make(binding.root, "Já conectado ✓", Snackbar.LENGTH_SHORT).show()
                    } else {
                        permissionLauncher.launch(healthManager.permissions)
                    }
                }
            }
        }
    }

    private fun refreshStatus() {
        lifecycleScope.launch {
            val statusText = when (healthManager.availability()) {
                Availability.NOT_SUPPORTED -> "não suportado"
                Availability.UPDATE_REQUIRED -> "instalação necessária"
                Availability.INSTALLED ->
                    if (healthManager.hasAllPermissions()) "conectado ✓" else "permissão necessária"
            }
            _binding?.tvSamsungStatus?.text = "Health Connect: $statusText"
            _binding?.btnConnectSamsung?.text =
                if (statusText == "conectado ✓") "Reconectar" else "Conectar"
            _binding?.tvLastSync?.text = "Último sync: ${SyncManager(requireContext()).getLastSyncFormatted()}"
        }
    }

    private fun openPlayStore() {
        val pkg = HealthConnectManager.HEALTH_CONNECT_PACKAGE
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")))
        } catch (_: Exception) {
            startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$pkg")))
        }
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
