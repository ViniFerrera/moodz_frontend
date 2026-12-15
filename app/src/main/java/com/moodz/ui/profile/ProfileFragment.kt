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

    override fun onResume() {
        super.onResume()
        // Verifica permissões ao voltar para a tela (ex: após retorno do diálogo Samsung Health)
        viewLifecycleOwner.lifecycleScope.launch {
            SamsungHealthManager.getInstance(requireContext()).checkPermissions()
        }
    }

    private fun setupSamsungHealthSection() {
        val healthManager = SamsungHealthManager.getInstance(requireContext())

        viewLifecycleOwner.lifecycleScope.launch {
            healthManager.connectionState.collectLatest { state ->
                updateSamsungStatus(state)
            }
        }

        binding.btnConnectSamsung.setOnClickListener {
            when (healthManager.connectionState.value) {
                ConnectionState.READY -> {
                    // Já tem permissões — nada a fazer
                    Snackbar.make(binding.root, "Samsung Health já está conectado", Snackbar.LENGTH_SHORT).show()
                }
                ConnectionState.UNAVAILABLE -> {
                    Snackbar.make(
                        binding.root,
                        "Samsung Health não está instalado neste dispositivo",
                        Snackbar.LENGTH_LONG
                    ).show()
                }
                ConnectionState.PERMISSIONS_NEEDED -> {
                    viewLifecycleOwner.lifecycleScope.launch {
                        val granted = healthManager.requestPermissions(requireActivity())
                        val msg = if (granted) "Samsung Health conectado!" else "Permissões não concedidas"
                        Snackbar.make(binding.root, msg, Snackbar.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun updateSamsungStatus(state: ConnectionState) {
        val (statusText, btnText) = when (state) {
            ConnectionState.READY -> "Conectado ✓" to "Reconectar"
            ConnectionState.PERMISSIONS_NEEDED -> "Permissão necessária" to "Conectar"
            ConnectionState.UNAVAILABLE -> "Não disponível" to "—"
        }
        binding.tvSamsungStatus.text = "Samsung Health: $statusText"
        binding.btnConnectSamsung.text = btnText
        binding.btnConnectSamsung.isEnabled = state != ConnectionState.UNAVAILABLE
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
