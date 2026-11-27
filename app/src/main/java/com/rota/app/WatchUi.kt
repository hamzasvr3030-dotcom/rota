package com.rota.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object WatchState {
    var type by mutableStateOf<MediaType?>(null)
    var status by mutableStateOf<MediaStatus?>(null)
    var genre by mutableStateOf<String?>(null)
    var grid by mutableStateOf(true)
    var q by mutableStateOf("")
}

@Composable
fun WatchScreen() {
    val d = Store.data
    var searching by remember { mutableStateOf(false) }
    var random by remember { mutableStateOf<MediaItem?>(null) }
    val list = d.media.filter { m ->
        (WatchState.type == null || m.type == WatchState.type || (WatchState.type == MediaType.SERIES && m.type == MediaType.MINI)) &&
            (WatchState.status == null || m.status == WatchState.status) && (WatchState.genre == null || m.genre == WatchState.genre) &&
            (WatchState.q.isBlank() || Fmt.fold(m.title + " " + m.genre + " " + m.people).contains(Fmt.fold(WatchState.q)))
    }.sortedWith(compareBy<MediaItem> { it.status.ordinal.let { o -> if (it.status == MediaStatus.WATCHING || it.status == MediaStatus.HALF) -1 else o } }.thenByDescending { it.updated })
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("İzleme Listesi") {
            IconButton(onClick = {
                val pool = list.filter { it.status == MediaStatus.TO_WATCH || it.status == MediaStatus.HALF }.ifEmpty { list }
                if (pool.isEmpty()) Snack.show("Seçilecek yapım yok") else random = pool.random()
            }) { Icon(Icons.Rounded.Casino, "Rastgele seç") }
            IconButton(onClick = { WatchState.grid = !WatchState.grid }) { Icon(if (WatchState.grid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView, "Görünüm") }
            IconButton(onClick = { searching = !searching; if (!searching) WatchState.q = "" }) { Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, "Ara") }
        }
        if (searching) Field(WatchState.q, { WatchState.q = it }, "Ad, tür ya da kişi ara", Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        PillRow(listOf<MediaType?>(null, MediaType.SERIES, MediaType.MOVIE), WatchState.type, { when (it) { null -> "Tümü"; MediaType.SERIES -> "Diziler"; MediaType.MOVIE -> "Filmler"; else -> it.label } }, RC.Purple) { WatchState.type = it }
        Spacer(Modifier.height(6.dp))
        PillRow(listOf<MediaStatus?>(null) + MediaStatus.entries, WatchState.status, { it?.label ?: "Her durum" }, RC.Pink) { WatchState.status = it }
        val genres = d.media.map { it.genre }.filter { it.isNotBlank() }.distinct()
        if (genres.size > 1) { Spacer(Modifier.height(6.dp)); PillRow(listOf<String?>(null) + genres, WatchState.genre, { it ?: "Tüm türler" }, RC.Blue) { WatchState.genre = it } }
        Spacer(Modifier.height(8.dp))
        if (d.media.isEmpty()) { Empty(Icons.Rounded.Movie, "Listen boş", "İzlemek istediğin ya da izlediğin film ve dizileri ekle.", "Yapım ekle") { Nav.go(Route.MediaEdit()) }; return@Column }
        if (WatchState.grid) LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (list.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Empty(Icons.Rounded.SearchOff, "Sonuç yok", "Filtreleri değiştir.") }
            items(list, key = { it.id }) { m -> PosterTile(m) }
            item(span = { GridItemSpan(maxLineSpan) }) { AddMediaButton() }
        } else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            items(list, key = { it.id }) { m -> MediaRow(m) }
            item { AddMediaButton() }
        }
    }
    random?.let { m ->
        AlertDialog(onDismissRequest = { random = null }, title = { Text("Bu akşam ne izlesek?") },
            text = { Row(verticalAlignment = Alignment.CenterVertically) { Cover(m.poster, m.title, RC.Purple, Modifier.size(width = 70.dp, height = 100.dp)); Column(Modifier.padding(start = 12.dp)) { Text(m.title, fontWeight = FontWeight.Bold, fontSize = 18.sp); Text(listOfNotNull(m.type.label, m.genre.ifBlank { null }, m.year?.toString()).joinToString(" · "), color = Muted) } } },
            confirmButton = { TextButton(onClick = { random = null; Nav.go(Route.MediaDetail(m.id)) }) { Text("Aç") } },
            dismissButton = { TextButton(onClick = { val pool = list.filter { it.id != m.id && (it.status == MediaStatus.TO_WATCH || it.status == MediaStatus.HALF) }.ifEmpty { list }; random = pool.randomOrNull() }) { Text("Başka") } })
    }
}

@Composable
private fun AddMediaButton() = GhostButton("Yapım Ekle", Modifier.fillMaxWidth(), Icons.Rounded.Add, RC.Purple) { Nav.go(Route.MediaEdit(type = WatchState.type)) }

private fun statusIcon(s: MediaStatus) = when (s) { MediaStatus.TO_WATCH -> Icons.Rounded.PlayCircle; MediaStatus.WATCHING -> Icons.Rounded.PauseCircle; MediaStatus.HALF -> Icons.Rounded.Timelapse; MediaStatus.WATCHED -> Icons.Rounded.CheckCircle; MediaStatus.DROPPED -> Icons.Rounded.Cancel }
private fun statusColor(s: MediaStatus) = when (s) { MediaStatus.WATCHED -> RC.Green; MediaStatus.DROPPED -> Color(0xFF8D99AE); MediaStatus.HALF -> RC.Orange; else -> RC.Purple }

@Composable
private fun PosterTile(m: MediaItem) {
    Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable { Nav.go(Route.MediaDetail(m.id)) }) {
        Box {
            Cover(m.poster, m.title, RC.Purple, Modifier.fillMaxWidth().aspectRatio(0.68f), 14.dp)
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))).padding(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(statusIcon(m.status), null, tint = statusColor(m.status), modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp))
                    Text(m.status.label, color = Color.White, fontSize = 13.sp)
                }
            }
            if (m.fav) Icon(Icons.Rounded.Favorite, "Favori", tint = RC.Pink, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp))
        }
        Text(m.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text(listOfNotNull(m.type.label, m.year?.toString(), if (m.totalEpisodes > 0) "${m.watchedEpisodes}/${m.totalEpisodes} bölüm" else null).joinToString(" · "), color = Muted, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun MediaRow(m: MediaItem) {
    RCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), pad = 10.dp, onClick = { Nav.go(Route.MediaDetail(m.id)) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(m.poster, m.title, RC.Purple, Modifier.size(width = 48.dp, height = 68.dp))
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(m.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(m.type.label, m.genre.ifBlank { null }, m.year?.toString()).joinToString(" · "), color = Muted, fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically) { Icon(statusIcon(m.status), null, tint = statusColor(m.status), modifier = Modifier.size(14.dp)); Text(" " + m.status.label, fontSize = 12.sp) }
            }
            if (m.rating > 0) Text("★ ${m.rating}", color = RC.Yellow, fontWeight = FontWeight.Bold)
        }
    }
}

// ============================ Ekle / düzenle ============================
@Composable
fun MediaEditScreen(id: String?, presetType: MediaType?) {
    val ex = id?.let { Store.media(it) }
    var m by remember { mutableStateOf(ex ?: MediaItem(title = "", type = presetType ?: MediaType.MOVIE)) }
    var seasonsText by remember { mutableStateOf(ex?.seasons?.joinToString(",") { "${it.episodes}" } ?: "") }
    val ctx = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { Images.save(ctx, it, "poster")?.let { p -> m = m.copy(poster = p) } } }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(if (ex == null) "Yapım ekle" else "Yapımı düzenle", back = { Nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Cover(m.poster, m.title.ifBlank { "?" }, RC.Purple, Modifier.size(width = 92.dp, height = 132.dp).clickable { Lock.suppress = true; pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
                Column(Modifier.padding(start = 14.dp)) {
                    Text("Poster", fontWeight = FontWeight.SemiBold); Text("Dokun, galeriden seç", color = Muted, fontSize = 13.sp)
                    if (m.poster.isNotBlank()) TextButton(onClick = { m = m.copy(poster = "") }) { Text("Kaldır") }
                }
            }
            Spacer(Modifier.height(10.dp))
            Field(m.title, { m = m.copy(title = it) }, "Ad")
            SmallLabel("Tür")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { MediaType.entries.forEach { t -> Pill(t.label, m.type == t, RC.Purple) { m = m.copy(type = t) } } }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(m.genre, { m = m.copy(genre = it) }, "Tür (Bilim kurgu…)", Modifier.weight(1.4f))
                Field(m.year?.toString() ?: "", { m = m.copy(year = it.filter(Char::isDigit).take(4).toIntOrNull()) }, "Yıl", Modifier.weight(1f), number = true)
            }
            if (m.type != MediaType.MOVIE) {
                SmallLabel("Sezonlar")
                Field(seasonsText, { seasonsText = it.filter { c -> c.isDigit() || c == ',' || c == ' ' } }, "Her sezonun bölüm sayısı, virgülle", placeholder = "Örn: 10,10,8")
                Text("Örnek: 3 sezon, 10-10-8 bölüm → 10,10,8", color = Muted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
            Field(if (m.minutes > 0) "${m.minutes}" else "", { m = m.copy(minutes = it.filter(Char::isDigit).take(4).toIntOrNull() ?: 0) }, if (m.type == MediaType.MOVIE) "Süre (dk)" else "Bölüm süresi (dk)", number = true)
            SmallLabel("Durum")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { MediaStatus.entries.forEach { s -> Pill(s.label, m.status == s, RC.Purple) { m = m.copy(status = s) } } }
            Spacer(Modifier.height(8.dp))
            Field(m.desc, { m = m.copy(desc = it) }, "Açıklama", singleLine = false, minLines = 2)
            Spacer(Modifier.height(6.dp))
            Field(m.people, { m = m.copy(people = it) }, "Kişiler (yönetmen, oyuncu — isteğe bağlı)")
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(m.companion, { m = m.copy(companion = it) }, "Kiminle (boş: tek başına)", Modifier.weight(1f))
                Field(m.collection, { m = m.copy(collection = it) }, "Koleksiyon", Modifier.weight(1f))
            }
            TagEditor(m.tags) { m = m.copy(tags = it) }
            Spacer(Modifier.height(60.dp))
        }
        PrimaryButton("Kaydet", Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), icon = Icons.Rounded.Check, color = RC.Purple, enabled = m.title.isNotBlank()) {
            val counts = seasonsText.split(',', ' ').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..999 }
            val seasons = if (m.type == MediaType.MOVIE) emptyList() else counts.mapIndexed { i, n ->
                val old = m.seasons.firstOrNull { it.no == i + 1 }
                Season(i + 1, n, old?.watched?.filter { it <= n } ?: emptyList(), old?.watchedAt?.filterKeys { it <= n } ?: emptyMap())
            }
            Store.saveMedia(m.copy(title = m.title.trim(), seasons = seasons, watchedOn = if (m.status == MediaStatus.WATCHED) (m.watchedOn ?: today()) else m.watchedOn))
            Nav.back(); if (ex == null) Snack.show("Eklendi")
        }
    }
}

// ============================ Ayrıntı ============================
@Composable
fun MediaDetailScreen(id: String) {
    val m = Store.media(id) ?: return Missing("Yapım")
    var season by remember { mutableIntStateOf(m.nextEpisode?.first ?: m.seasons.firstOrNull()?.no ?: 1) }
    var watchDlg by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf(false) }
    var showSpoiler by remember { mutableStateOf(false) }
    val logs = Store.data.watchLogs.filter { it.mediaId == id }.sortedByDescending { it.at }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("", back = { Nav.back() }) {
            IconButton(onClick = { Store.saveMedia(m.copy(fav = !m.fav)) }) { Icon(if (m.fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favori", tint = if (m.fav) RC.Pink else Ink) }
            IconButton(onClick = { Nav.go(Route.MediaEdit(id)) }) { Icon(Icons.Rounded.Edit, "Düzenle") }
            IconButton(onClick = { del = true }) { Icon(Icons.Rounded.Delete, "Sil") }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp)) {
            item {
                Row {
                    Cover(m.poster, m.title, RC.Purple, Modifier.size(width = 110.dp, height = 160.dp), 12.dp)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(m.title, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        Text(listOfNotNull(m.type.label, m.genre.ifBlank { null }, m.year?.toString(), if (m.minutes > 0) Fmt.dur(m.minutes) else null).joinToString(" · "), color = Muted)
                        Spacer(Modifier.height(6.dp)); Stars(m.rating, 22.dp) { Store.saveMedia(m.copy(rating = it)) }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) { Icon(statusIcon(m.status), null, tint = statusColor(m.status)); Text(" " + m.status.label, fontWeight = FontWeight.SemiBold) }
                        m.watchedOn?.let { Text("İzlendi: ${Fmt.day(it)}" + if (m.companion.isNotBlank()) " · ${m.companion} ile" else "", color = Muted, fontSize = 13.sp) }
                    }
                }
                if (m.desc.isNotBlank()) Text(m.desc, Modifier.padding(top = 12.dp))
                if (m.people.isNotBlank()) Text("Kişiler: ${m.people}", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                SmallLabel("Durumu değiştir")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MediaStatus.entries.forEach { s -> Pill(s.label, m.status == s, statusColor(s)) { if (s == MediaStatus.WATCHED && m.type == MediaType.MOVIE) watchDlg = true else Store.saveMedia(m.copy(status = s)) } }
                }
                if (m.type == MediaType.MOVIE) PrimaryButton("İzledim olarak kaydet", Modifier.fillMaxWidth().padding(top = 14.dp), Icons.Rounded.CheckCircle, RC.Purple) { watchDlg = true }
            }
            if (m.type != MediaType.MOVIE) {
                item {
                    val tot = m.totalEpisodes
                    SectionHead("Bölümler")
                    if (tot == 0) Text("Sezon/bölüm bilgisi yok. Düzenle'den ekle.", color = Muted)
                    else {
                        Row { Text("${m.watchedEpisodes} / $tot bölüm", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)); m.nextEpisode?.let { Text("Sıradaki: S${it.first} B${it.second}", color = RC.Purple, fontWeight = FontWeight.SemiBold) } }
                        Spacer(Modifier.height(6.dp)); Bar(m.watchedEpisodes.toFloat() / tot, RC.Purple)
                        m.nextEpisode?.let { (s, e) -> PrimaryButton("S$s B$e izlendi", Modifier.fillMaxWidth().padding(top = 12.dp), Icons.Rounded.Check, RC.Purple) { Store.toggleEpisode(m.id, s, e); season = s } }
                        Spacer(Modifier.height(10.dp))
                        PillRow(m.seasons.map { it.no }, season, { "Sezon $it" }, RC.Purple) { season = it }
                    }
                }
                m.seasons.firstOrNull { it.no == season }?.let { s ->
                    item {
                        FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            (1..s.episodes).forEach { e ->
                                val w = e in s.watched
                                Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(if (w) RC.Purple else LocalPal.current.surface2)
                                    .border(1.dp, if (w) RC.Purple else LocalPal.current.line, RoundedCornerShape(12.dp)).clickable { Store.toggleEpisode(m.id, s.no, e) }, contentAlignment = Alignment.Center) {
                                    Text("$e", color = if (w) Color.White else Ink, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        Row(Modifier.padding(top = 8.dp)) {
                            TextButton(onClick = { (1..s.episodes).filter { it !in s.watched }.forEach { Store.toggleEpisode(m.id, s.no, it) } }) { Text("Sezonu izlendi yap") }
                            TextButton(onClick = { s.watched.toList().forEach { Store.toggleEpisode(m.id, s.no, it) } }) { Text("Sezonu sıfırla") }
                        }
                    }
                }
            }
            item {
                var review by remember(m.id) { mutableStateOf(m.review) }
                var spoiler by remember(m.id) { mutableStateOf(m.spoiler) }
                SectionHead("Yorum")
                Field(review, { review = it }, "Kısa yorumun", singleLine = false, minLines = 3)
                Spacer(Modifier.height(8.dp))
                if (showSpoiler || spoiler.isBlank()) Field(spoiler, { spoiler = it }, "Spoiler notu (gizli tutulur)", singleLine = false, minLines = 2)
                else RCard(Modifier.fillMaxWidth(), onClick = { showSpoiler = true }) { Text("⚠ Spoiler içeren not gizli — göstermek için dokun", color = RC.Orange) }
                GhostButton("Kaydet", Modifier.fillMaxWidth().padding(top = 8.dp), color = RC.Purple) { Store.saveMedia(m.copy(review = review, spoiler = spoiler)); Snack.show("Kaydedildi") }
                if (logs.isNotEmpty()) {
                    SectionHead("İzleme geçmişi")
                    logs.take(30).forEach { l ->
                        Text(Fmt.day(l.day) + (if (l.episode != null) " · S${l.season} B${l.episode}" else " · izlendi") + (if (l.companion.isNotBlank()) " · ${l.companion} ile" else ""), color = Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 3.dp))
                    }
                }
                Spacer(Modifier.height(30.dp))
            }
        }
    }
    if (watchDlg) {
        var day by remember { mutableStateOf(today()) }
        var comp by remember { mutableStateOf(m.companion) }
        var pick by remember { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { watchDlg = false }, title = { Text("İzleme kaydı") },
            text = { Column {
                PickRow(Icons.Rounded.CalendarMonth, "Ne zaman", dayLabel(day)) { pick = true }
                Field(comp, { comp = it }, "Kiminle (boş: tek başına)")
            } },
            confirmButton = { TextButton(onClick = { Store.markWatched(m.id, day, comp); watchDlg = false; Snack.show("İzlendi olarak kaydedildi") }) { Text("Kaydet") } },
            dismissButton = { TextButton(onClick = { watchDlg = false }) { Text("Vazgeç") } })
        if (pick) DatePick(day, { pick = false }) { it?.let { x -> day = x } }
    }
    if (del) Confirm("Yapımı sil", "\"${m.title}\" çöp kutusuna taşınacak.", onDismiss = { del = false }) { Store.deleteMedia(id); Nav.back() }
}
