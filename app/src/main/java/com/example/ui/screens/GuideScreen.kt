package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

private data class GuideTopic(
    val icon: ImageVector,
    val title: String,
    val summary: String,
    val steps: List<String>
)

@Composable
fun GuideScreen(
    onOpenLoginPortal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val checklistItems = remember {
        listOf(
            "Menyiapkan kredensial akun kedinasan yang terdaftar di tte.polri.go.id",
            "Menyiapkan Passphrase sertifikat elektronik (jangan simpan di catatan tidak terenkripsi)",
            "Menyiapkan dokumen PDF final yang akan ditandatangani di penyimpanan ponsel",
            "Memastikan koneksi internet stabil dan tidak menggunakan Wi-Fi publik terbuka"
        )
    }
    val checkedStates = remember { mutableStateListOf(false, false, false, false) }

    val topics = remember {
        listOf(
            GuideTopic(
                icon = Icons.Filled.Lock,
                title = "1. Masuk ke Portal tte.polri.go.id/masuk",
                summary = "Cara login dengan aman melalui peramban terenkripsi di aplikasi.",
                steps = listOf(
                    "Ketuk tombol \"Masuk ke Portal TTE\" di Beranda atau buka tab Portal TTE.",
                    "Pastikan indikator gembok HTTPS aktif pada bilah atas dan alamat domain adalah tte.polri.go.id.",
                    "Masukkan username/NRP/NIP serta kata sandi akun Anda langsung pada halaman resmi portal.",
                    "Aplikasi tidak pernah merekam atau menyimpan kata sandi maupun passphrase Anda."
                )
            ),
            GuideTopic(
                icon = Icons.Filled.DesktopWindows,
                title = "2. Mengatasi Tampilan Terpotong di Layar Kecil",
                summary = "Gunakan Mode Desktop dan gestur cubit untuk mengatur posisi tanda tangan.",
                steps = listOf(
                    "Jika tabel dokumen, dialog pratinjau PDF, atau tombol tanda tangan sulit dijangkau di layar HP, ketuk ikon Mode Desktop di bilah atas tab Portal TTE.",
                    "Anda dapat mencubit layar (pinch-to-zoom) untuk memperbesar area penempatan spesimen TTE/paraf.",
                    "Putar perangkat ke mode lanskap (mendatar) untuk ruang kerja pratinjau dokumen yang lebih lega."
                )
            ),
            GuideTopic(
                icon = Icons.Filled.FileUpload,
                title = "3. Mengunggah Dokumen PDF dari HP",
                summary = "Pemilih berkas sistem Android tanpa izin akses penyimpanan berlebih.",
                steps = listOf(
                    "Saat menekan tombol unggah/pilih file di portal, aplikasi akan membuka pemilih dokumen sistem Android.",
                    "Pilih berkas PDF dari folder Unduhan, Dokumen, atau Google Drive Anda.",
                    "Pastikan ukuran dan format berkas sesuai ketentuan yang diminta oleh portal TTE."
                )
            ),
            GuideTopic(
                icon = Icons.Filled.FileDownload,
                title = "4. Mengunduh & Membagikan Hasil TTE",
                summary = "Dokumen tersimpan ke folder Unduhan dan muncul di tab Unduhan aplikasi.",
                steps = listOf(
                    "Ketika Anda mengunduh dokumen yang telah ditandatangani, file otomatis diproses ke folder Download perangkat.",
                    "Buka tab Unduhan di aplikasi ini untuk memeriksa status unduhan, membuka PDF dengan penampil dokumen, atau membagikannya langsung.",
                    "Anda juga dapat memeriksa keabsahan tanda tangan elektronik PDF melalui pembaca PDF resmi atau portal verifikasi."
                )
            ),
            GuideTopic(
                icon = Icons.Filled.Key,
                title = "5. Menjaga Keamanan Akun & Sesi Login",
                summary = "Langkah wajib setelah selesai menandatangani dokumen di perangkat seluler.",
                steps = listOf(
                    "Selalu lakukan Keluar (Logout) dari portal setelah selesai menandatangani dokumen.",
                    "Jika menggunakan perangkat bersama atau ingin menghapus jejak sesi, gunakan menu \"Bersihkan Sesi & Cache\" di bilah portal atau tab Unduhan & Setelan.",
                    "Jangan pernah membagikan Passphrase atau kode OTP kepada siapa pun."
                )
            )
        )
    }

    var expandedIndex by remember { mutableStateOf(0) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Daftar Persiapan Akses Mobile",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        checklistItems.forEachIndexed { idx, label ->
                            val isChecked = checkedStates[idx]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { checkedStates[idx] = !isChecked }
                                    .padding(vertical = 6.dp, horizontal = 4.dp)
                                    .testTag("guide_checklist_$idx"),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (isChecked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                    contentDescription = if (isChecked) "Sudah siap" else "Belum dicentang",
                                    tint = if (isChecked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Button(
                            onClick = onOpenLoginPortal,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(top = 4.dp)
                                .testTag("guide_open_portal_button")
                        ) {
                            Text("Lanjut ke Portal Masuk TTE")
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Panduan Penggunaan & Pemecahan Masalah",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            itemsIndexed(topics) { index, topic ->
                val isExpanded = expandedIndex == index
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { expandedIndex = if (isExpanded) -1 else index }
                        .testTag("guide_topic_$index"),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = topic.icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = topic.title,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = topic.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (isExpanded) "Tutup panduan" else "Buka panduan"
                            )
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            Column(
                                modifier = Modifier.padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                topic.steps.forEachIndexed { stepIndex, step ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = "${stepIndex + 1}.",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = step,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}
