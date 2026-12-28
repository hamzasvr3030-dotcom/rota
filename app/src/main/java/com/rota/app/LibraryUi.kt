package com.rota.app

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.io.File

/** Galeriden seçilen kapağı uygulama içine kopyalar (kaynak silinse de kalır). */
object Images {
    fun save(ctx: Context, uri: Uri, prefix: String): String? = try {
        val dir = File(ctx.filesDir, "covers").apply { mkdirs() }
        val f = File(dir, "$prefix-${newId()}.jpg")
        val src = ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) } ?: return null
        // boyutlandır: uzun kenar en çok 900 px
        val sc = 900f / maxOf(src.width, src.height)
        val bm = if (sc < 1f) android.graphics.Bitmap.createScaledBitmap(src, (src.width * sc).toInt(), (src.height * sc).toInt(), true) else src
        f.outputStream().use { bm.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
        f.absolutePath
    } catch (_: Exception) { null }
}

enum class LibFilter(val label: String) { ALL("Tümü"), READING("Okuduklarım"), TO_READ("Okunacaklar"), DONE("Bitti"), PAUSED("Ara verildi"), DROPPED("Vazgeçildi"), FAV("Favoriler") }

object LibState { var filter by mutableStateOf(LibFilter.ALL); var shelf by mutableStateOf<String?>(null); var q by mutableStateOf("") }

@Composable
fun LibraryScreen() {
    val d = Store.data
    var searching by remember { mutableStateOf(false) }
    val list = d.books.filter { b ->
        when (LibState.filter) {
            LibFilter.ALL -> true; LibFilter.READING -> b.status == BookStatus.READING; LibFilter.TO_READ -> b.status == BookStatus.TO_READ
            LibFilter.DONE -> b.status == BookStatus.DONE; LibFilter.PAUSED -> b.status == BookStatus.PAUSED; LibFilter.DROPPED -> b.status == BookStatus.DROPPED; LibFilter.FAV -> b.fav
        } && (LibState.shelf == null || b.shelf == LibState.shelf || (LibState.shelf!!.startsWith("seri:") && b.series == LibState.shelf!!.removePrefix("seri:")))
            && (LibState.q.isBlank() || Fmt.fold(b.title + " " + b.author + " " + b.series).contains(Fmt.fold(LibState.q)))
    }.sortedWith(compareBy<Book> { it.status != BookStatus.READING }.thenByDescending { it.updated })
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Kitaplık") {
            IconButton(onClick = { Nav.go(Route.Secim("kitap")) }) { Icon(Icons.Rounded.Checklist, "Çoklu seç") }
            IconButton(onClick = { searching = !searching; if (!searching) LibState.q = "" }) { Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, "Ara") }
        }
        if (searching) Field(LibState.q, { LibState.q = it }, "Kitap, yazar ya da seri ara", Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        PillRow(LibFilter.entries, LibState.filter, { it.label }, RC.BookBlue) { LibState.filter = it }
        val shelves = (d.settings.shelves + d.books.map { it.shelf }).filter { it.isNotBlank() }.distinct()
        val series = d.books.map { it.series }.filter { it.isNotBlank() }.distinct()
        if (shelves.isNotEmpty() || series.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            val opts = listOf<String?>(null) + shelves + series.map { "seri:$it" }
            PillRow(opts, LibState.shelf, { it?.let { s -> if (s.startsWith("seri:")) "Seri: " + s.removePrefix("seri:") else s } ?: "Tüm raflar" }, RC.Purple) { LibState.shelf = it }
        }
        Spacer(Modifier.height(8.dp))
        if (d.books.isEmpty()) { Empty(Icons.AutoMirrored_MenuBook, "Kitaplığın boş", "Okuduğun ya da okumak istediğin ilk kitabı ekle.", "Kitap ekle") { Nav.go(Route.BookEdit()) }; return@Column }
        LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (LibState.filter == LibFilter.ALL && LibState.q.isBlank()) item(span = { GridItemSpan(maxLineSpan) }) {
                val ch = Reading.challenge(d.books, d.settings.yearBookGoal)
                RCard(Modifier.fillMaxWidth(), accent = RC.Blue) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Cap("${java.time.LocalDate.now().year} okuma hedefi", RC.Blue)
                            Text("${ch.done}/${ch.goal}", fontFamily = InterDisplay, fontWeight = FontWeight.Black, fontSize = 28.sp)
                            Text(when { ch.diff > 0 -> "Hedefin ${ch.diff} kitap önündesin"; ch.diff < 0 -> "Hedefin ${-ch.diff} kitap gerisindesin · haftada ${"%.1f".format(ch.perWeek).replace(',', '.').removeSuffix(".0").replace('.', ',')} kitap yetiyor"; else -> "Tam hedef çizgisindesin" }, color = Muted, fontSize = 13.sp)
                        }
                        Ring(ch.done.toFloat() / ch.goal.coerceAtLeast(1), 58.dp, 6.dp, RC.Blue, RC.Amber) { Text("%${ch.done * 100 / ch.goal.coerceAtLeast(1)}", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Pill("Hedef −", false) { Store.settings { it.copy(yearBookGoal = (it.yearBookGoal - 1).coerceAtLeast(1)) } }
                        Pill("Hedef +", false) { Store.settings { it.copy(yearBookGoal = it.yearBookGoal + 1) } }
                        Spacer(Modifier.weight(1f))
                        Text("Alıntılar ›", color = RC.Blue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { Nav.go(Route.Quotes) })
                    }
                    val notion = d.books.count { it.shelf == "Notion" || it.notionId.isNotBlank() }
                    if (notion > 0) Text("NOTION RAFI · $notion kitap" + if (d.settings.notionSync) " · iki yönlü eşitleniyor" else "", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(top = 8.dp).clickable { Nav.go(Route.Connect) })
                }
            }
            val goal = d.settings.dailyPageGoal
            if (goal > 0 && LibState.filter == LibFilter.ALL && LibState.q.isBlank()) item(span = { GridItemSpan(maxLineSpan) }) {
                val pages = Store.pagesOn(today())
                RCard(Modifier.fillMaxWidth(), accent = RC.BookBlue) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Ring(pages.toFloat() / goal, 54.dp, 6.dp, RC.BookBlue, RC.Blue) { Text("$pages", fontWeight = FontWeight.Bold) }
                        Column(Modifier.padding(start = 14.dp)) {
                            Text("Bugünkü okuma hedefi", fontWeight = FontWeight.SemiBold)
                            Text(if (pages >= goal) "Hedef tamam: $pages / $goal sayfa" else "$pages / $goal sayfa · ${goal - pages} kaldı", color = Muted, fontSize = 13.sp)
                        }
                    }
                }
            }
            if (list.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Empty(Icons.Rounded.SearchOff, "Sonuç yok", "Filtreyi değiştir ya da yeni kitap ekle.") }
            items(list, key = { it.id }) { b -> BookTile(b) }
            item(span = { GridItemSpan(maxLineSpan) }) { GhostButton("Kitap Ekle", Modifier.fillMaxWidth(), Icons.Rounded.Add) { Nav.go(Route.BookEdit()) } }
        }
    }
}

@Composable
private fun BookTile(b: Book) {
    Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable { Nav.go(Route.BookDetail(b.id)) }) {
        Box {
            Cover(b.cover, b.title, RC.BookBlue, Modifier.fillMaxWidth().aspectRatio(0.68f), 14.dp)
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)))).padding(8.dp)) {
                Column {
                    Text("%${b.percent}", color = Color.White, fontWeight = FontWeight.Bold)
                    Bar(b.percent / 100f, RC.BookBlue, height = 4.dp)
                }
            }
            if (b.fav) Icon(Icons.Rounded.Favorite, "Favori", tint = RC.Pink, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp))
        }
        Text(b.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text(listOf(b.author, b.status.label).filter { it.isNotBlank() }.joinToString(" · "), color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ============================ Kitap ekle / düzenle ============================
@Composable
fun BookEditScreen(id: String?) {
    val ex = id?.let { Store.book(it) }
    var b by remember { mutableStateOf(ex ?: Book(title = "")) }
    val ctx = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { Images.save(ctx, it, "book")?.let { p -> b = b.copy(cover = p) } } }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(if (ex == null) "Kitap ekle" else "Kitabı düzenle", back = { Nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Cover(b.cover, b.title.ifBlank { "?" }, RC.BookBlue, Modifier.size(width = 92.dp, height = 132.dp).clickable { Lock.suppress = true; pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
                Column(Modifier.padding(start = 14.dp)) {
                    Text("Kapak", fontWeight = FontWeight.SemiBold)
                    Text("Görsele dokun, galeriden seç", color = Muted, fontSize = 13.sp)
                    if (b.cover.isNotBlank()) TextButton(onClick = { b = b.copy(cover = "") }) { Text("Kaldır") }
                }
            }
            Spacer(Modifier.height(10.dp))
            Field(b.title, { b = b.copy(title = it) }, "Kitap adı")
            Spacer(Modifier.height(6.dp)); Field(b.author, { b = b.copy(author = it) }, "Yazar")
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(b.series, { b = b.copy(series = it) }, "Seri", Modifier.weight(1f))
                Field(b.genre, { b = b.copy(genre = it) }, "Tür", Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(if (b.pages > 0) "${b.pages}" else "", { b = b.copy(pages = it.filter(Char::isDigit).take(5).toIntOrNull() ?: 0) }, "Toplam sayfa", Modifier.weight(1f), number = true)
                Field(if (b.currentPage > 0) "${b.currentPage}" else "", { b = b.copy(currentPage = it.filter(Char::isDigit).take(5).toIntOrNull() ?: 0) }, "Şu anki sayfa", Modifier.weight(1f), number = true)
            }
            if (b.pages > 0 && b.currentPage > b.pages) Text("Şu anki sayfa toplamdan büyük olamaz; kaydederken düzeltilecek.", color = RC.Orange, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(b.year?.toString() ?: "", { b = b.copy(year = it.filter(Char::isDigit).take(4).toIntOrNull()) }, "Yıl", Modifier.weight(1f), number = true)
                Field(b.isbn, { b = b.copy(isbn = it.filter { c -> c.isDigit() || c == 'X' || c == '-' }) }, "ISBN (isteğe bağlı)", Modifier.weight(1.4f))
            }
            SmallLabel("Durum")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { BookStatus.entries.forEach { s -> Pill(s.label, b.status == s, RC.BookBlue) { b = b.copy(status = s) } } }
            SmallLabel("Format")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { BookFormat.entries.forEach { f -> Pill(f.label, b.format == f, RC.BookBlue) { b = b.copy(format = f) } } }
            SmallLabel("Raf")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                (Store.s.shelves + Store.data.books.map { it.shelf }).filter { it.isNotBlank() }.distinct().forEach { s -> Pill(s, b.shelf == s, RC.Purple) { b = b.copy(shelf = if (b.shelf == s) "" else s) } }
            }
            Field(b.shelf, { b = b.copy(shelf = it) }, "Yeni raf adı", Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(6.dp))
            Field(b.desc, { b = b.copy(desc = it) }, "Kısa açıklama", singleLine = false, minLines = 2)
            TagEditor(b.tags) { b = b.copy(tags = it) }
            Spacer(Modifier.height(60.dp))
        }
        PrimaryButton("Kaydet", Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), icon = Icons.Rounded.Check, color = RC.BookBlue, enabled = b.title.isNotBlank()) {
            val fixed = b.copy(title = b.title.trim(),
                started = b.started ?: if (b.status == BookStatus.READING || b.currentPage > 0) today() else null,
                finished = if (b.status == BookStatus.DONE) (b.finished ?: today()) else b.finished,
                currentPage = if (b.status == BookStatus.DONE && b.pages > 0) b.pages else b.currentPage)
            Store.saveBook(fixed); Nav.back()
            if (ex == null) Snack.show("Kitap eklendi")
        }
    }
}

// ============================ Kitap ayrıntısı ============================
@Composable
fun BookDetailScreen(id: String) {
    val b = Store.book(id) ?: return Missing("Kitap")
    var tab by remember { mutableIntStateOf(0) }
    var pageDlg by remember { mutableStateOf(false) }
    var noteDlg by remember { mutableStateOf<Boolean?>(null) }
    var del by remember { mutableStateOf(false) }
    var finishAsk by remember { mutableStateOf(false) }
    val d = Store.data
    val notes = d.bookNotes.filter { it.bookId == id }.sortedByDescending { it.at }
    val sessions = d.sessions.filter { it.bookId == id }.sortedByDescending { it.start }
    // kitap bitince ilgili görevi tamamlama önerisi (kullanıcı onayıyla)
    val relatedTask = remember(b.status) { if (b.status == BookStatus.DONE) d.tasks.firstOrNull { it.status == TaskStatus.OPEN && Fmt.fold(it.title).contains(Fmt.fold(b.title)) } else null }
    LaunchedEffect(relatedTask) { if (relatedTask != null) finishAsk = true }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("", back = { Nav.back() }) {
            IconButton(onClick = { Store.saveBook(b.copy(fav = !b.fav)) }) { Icon(if (b.fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favori", tint = if (b.fav) RC.Pink else Ink) }
            IconButton(onClick = { Share.text("${b.title} — ${b.author}\n%${b.percent} · ${b.currentPage}/${b.pages} sayfa" + (if (b.rating > 0) "\nPuanım: ${"★".repeat(b.rating)}" else "") + (if (b.review.isNotBlank()) "\n\n${b.review}" else "")) }) { Icon(Icons.Rounded.Share, "Paylaş") }
            IconButton(onClick = { Nav.go(Route.BookEdit(id)) }) { Icon(Icons.Rounded.Edit, "Düzenle") }
            IconButton(onClick = { del = true }) { Icon(Icons.Rounded.Delete, "Sil") }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp)) {
            item {
                Row {
                    Cover(b.cover, b.title, RC.BookBlue, Modifier.size(width = 110.dp, height = 160.dp), 12.dp)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(b.title, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        if (b.author.isNotBlank()) Text(b.author, color = Muted)
                        if (b.series.isNotBlank()) Text("Seri: ${b.series}", color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(6.dp))
                        Stars(b.rating, 22.dp) { Store.saveBook(b.copy(rating = it)) }
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Badge2(b.status.label, RC.BookBlue); if (b.genre.isNotBlank()) Badge2(b.genre, RC.Purple); Badge2(b.format.label, RC.Blue)
                            b.year?.let { Badge2("$it", RC.Orange) }
                        }
                    }
                }
                if (b.desc.isNotBlank()) Text(b.desc, Modifier.padding(top = 14.dp), fontSize = 15.sp)
                Spacer(Modifier.height(14.dp))
                Row { Text("Okuma ilerlemem", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)); Text("%${b.percent}", fontWeight = FontWeight.Bold, color = RC.BookBlue) }
                Spacer(Modifier.height(6.dp)); Bar(b.percent / 100f, RC.BookBlue, height = 8.dp)
                Row(Modifier.padding(top = 6.dp)) {
                    Text(if (b.pages > 0) "Kalan sayfa" else "Toplam sayfa girilmedi", color = Muted, modifier = Modifier.weight(1f))
                    if (b.pages > 0) Text("${b.remaining} / ${b.pages}", fontWeight = FontWeight.SemiBold)
                }
                val sp = sessions.sumOf { it.pages }; val sm = sessions.sumOf { it.minutes }
                Reading.finishDay(b, d.sessions)?.let { fd -> val x = java.time.LocalDate.ofEpochDay(fd); Text("Bu hızla ${x.dayOfMonth} ${Fmt.month(x.monthValue)} tarihinde bitirirsin", color = RC.Blue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp)) }
                if (sm > 0 && b.remaining > 0) Text("Bu hızla (${sp * 60 / sm} sayfa/sa) kalan yaklaşık ${Fmt.dur(b.remaining * sm / sp.coerceAtLeast(1))}", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Sayfa gir", Modifier.weight(1f), Icons.Rounded.Edit, RC.BookBlue) { pageDlg = true }
                    PrimaryButton(if (b.status == BookStatus.DONE) "Yeniden oku" else "Okumaya devam et", Modifier.weight(1.4f), Icons.Rounded.PlayArrow, RC.BookBlue) {
                        if (b.status == BookStatus.DONE) Store.saveBook(b.copy(status = BookStatus.READING, currentPage = 0, finished = null)) else Nav.go(Route.Reading(id))
                    }
                }
                TabRow(tab, containerColor = Color.Transparent, contentColor = RC.BookBlue) {
                    listOf("Notlar", "Oturumlar", "Değerlendirme").forEachIndexed { i, l -> Tab(tab == i, { tab = i }, text = { Text(l) }) }
                }
                Spacer(Modifier.height(10.dp))
            }
            when (tab) {
                0 -> {
                    item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { GhostButton("Not", Modifier.weight(1f), Icons.AutoMirrored.Rounded.Notes, RC.Purple) { noteDlg = false }; GhostButton("Alıntı", Modifier.weight(1f), Icons.Rounded.FormatQuote, RC.Pink) { noteDlg = true } } }
                    if (notes.isEmpty()) item { Text("Henüz not ya da alıntı yok.", color = Muted, modifier = Modifier.padding(vertical = 12.dp)) }
                    items(notes, key = { it.id }) { n ->
                        RCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), accent = if (n.quote) RC.Pink else null) {
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(if (n.quote) Icons.Rounded.FormatQuote else Icons.AutoMirrored.Rounded.Notes, null, tint = if (n.quote) RC.Pink else RC.Purple)
                                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                    Text(n.text, fontStyle = if (n.quote) FontStyle.Italic else FontStyle.Normal)
                                    Text(listOfNotNull(n.page?.let { "s. $it" }, Fmt.stamp(n.at)).joinToString(" · "), color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                                }
                                IconButton(onClick = { Store.deleteBookNote(n.id); Snack.show("Silindi") { Store.addBookNote(n) } }, Modifier.size(32.dp)) { Icon(Icons.Rounded.Close, "Sil", tint = Muted) }
                            }
                        }
                    }
                }
                1 -> {
                    if (sessions.isEmpty()) item { Text("Okuma oturumu yok. \"Okumaya devam et\" ile sayaç başlat.", color = Muted, modifier = Modifier.padding(vertical = 12.dp)) }
                    else item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatTile("${sessions.sumOf { it.pages }}", "Sayfa", Icons.AutoMirrored_MenuBook, RC.BookBlue, Modifier.weight(1f))
                            StatTile(Fmt.dur(sessions.sumOf { it.minutes }), "Süre", Icons.Rounded.Timer, RC.Blue, Modifier.weight(1f))
                            StatTile("${sessions.size}", "Oturum", Icons.Rounded.Event, RC.Purple, Modifier.weight(1f))
                        }
                    }
                    items(sessions, key = { it.id }) { s ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Timer, null, tint = RC.BookBlue)
                            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                                Text("s. ${s.fromPage} → ${s.toPage} (${s.pages} sayfa)", fontWeight = FontWeight.Medium)
                                Text("${Fmt.stamp(s.start)} · ${Fmt.dur(s.minutes)}", color = Muted, fontSize = 12.sp)
                            }
                        }
                    }
                }
                else -> item {
                    var review by remember(b.id) { mutableStateOf(b.review) }
                    var closing by remember(b.id) { mutableStateOf(b.closing) }
                    Text("Puanın", style = Label, color = Muted); Stars(b.rating, 32.dp) { Store.saveBook(b.copy(rating = it)) }
                    Spacer(Modifier.height(10.dp))
                    Field(review, { review = it }, "İnceleme", singleLine = false, minLines = 4)
                    Spacer(Modifier.height(8.dp))
                    Field(closing, { closing = it }, "Kapanış cümlesi (kitap sonu notu)", singleLine = false, minLines = 2)
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton("Kaydet", Modifier.fillMaxWidth(), color = RC.BookBlue) { Store.saveBook(b.copy(review = review, closing = closing)); Snack.show("Kaydedildi") }
                    b.started?.let { Text("Başladın: ${Fmt.day(it)}" + (b.finished?.let { f -> " · Bitirdin: ${Fmt.day(f)} (${f - it + 1} gün)" } ?: ""), color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp)) }
                    Spacer(Modifier.height(30.dp))
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
    if (pageDlg) PageDialog(b) { pageDlg = false }
    noteDlg?.let { q -> BookNoteDialog(b, q) { noteDlg = null } }
    if (del) DeleteBookDialog(b) { del = false }
    if (finishAsk && relatedTask != null) Confirm("Kitap bitti 🎉", "\"${relatedTask.title}\" görevini de tamamlandı olarak işaretleyelim mi?", confirm = "Tamamla", danger = false,
        onDismiss = { finishAsk = false }) { Store.toggleDone(relatedTask.id) }
}

@Composable
private fun PageDialog(b: Book, dismiss: () -> Unit) {
    var page by remember { mutableStateOf(b.currentPage.toString()) }
    var total by remember { mutableStateOf(if (b.pages > 0) b.pages.toString() else "") }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Kaçıncı sayfadasın?") },
        text = {
            Column {
                Field(page, { page = it.filter(Char::isDigit).take(5) }, "Şu anki sayfa", number = true)
                if (b.pages == 0) { Spacer(Modifier.height(8.dp)); Field(total, { total = it.filter(Char::isDigit).take(5) }, "Toplam sayfa", number = true) }
                val p = page.toIntOrNull() ?: 0; val tot = total.toIntOrNull() ?: 0
                if (tot > 0) Text("%${(p * 100 / tot).coerceIn(0, 100)} · ${(tot - p).coerceAtLeast(0)} sayfa kalır", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { TextButton(onClick = {
            val p = page.toIntOrNull() ?: 0; val tot = total.toIntOrNull() ?: 0
            if (b.pages == 0 && tot > 0) Store.saveBook(b.copy(pages = tot))
            // sayfa farkını tek seferlik oturum olarak kaydet (istatistik için)
            if (p > b.currentPage) Store.update { d -> d.copy(sessions = d.sessions + ReadingSession(bookId = b.id, start = now(), minutes = 0, fromPage = b.currentPage, toPage = p)) }
            Store.setPage(b.id, p); dismiss()
        }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Vazgeç") } })
}

@Composable
private fun BookNoteDialog(b: Book, quote: Boolean, dismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var page by remember { mutableStateOf(if (b.currentPage > 0) b.currentPage.toString() else "") }
    AlertDialog(onDismissRequest = dismiss, title = { Text(if (quote) "Alıntı ekle" else "Not ekle") },
        text = { Column { Field(text, { text = it }, if (quote) "Alıntı" else "Not", singleLine = false, minLines = 3); Spacer(Modifier.height(8.dp)); Field(page, { page = it.filter(Char::isDigit).take(5) }, "Sayfa", number = true) } },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { Store.addBookNote(BookNote(bookId = b.id, text = text.trim(), page = page.toIntOrNull(), quote = quote)); dismiss() }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Vazgeç") } })
}

@Composable
private fun DeleteBookDialog(b: Book, dismiss: () -> Unit) {
    val n = Store.data.bookNotes.count { it.bookId == b.id } + Store.data.sessions.count { it.bookId == b.id }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Kitabı sil") },
        text = { Text("\"${b.title}\" çöp kutusuna taşınacak." + if (n > 0) "\nBu kitaba bağlı $n not/oturum var. Ne yapalım?" else "") },
        confirmButton = { TextButton(onClick = { Store.deleteBook(b.id, keepNotes = false); dismiss(); Nav.back() }) { Text(if (n > 0) "Hepsini sil" else "Sil", color = RC.Red) } },
        dismissButton = { Row { if (n > 0) TextButton(onClick = { Store.deleteBook(b.id, keepNotes = true); dismiss(); Nav.back() }) { Text("Notları koru") }; TextButton(onClick = dismiss) { Text("Vazgeç") } } })
}

// ============================ Okuma oturumu ============================
@Composable
fun ReadingScreen(bookId: String) {
    val b = Store.book(bookId) ?: return Missing("Kitap")
    var running by remember { mutableStateOf(true) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var lastTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val startAt = remember { now() }
    var finish by remember { mutableStateOf(false) }
    LaunchedEffect(running) {
        lastTick = System.currentTimeMillis()
        while (running) { delay(500); val n = System.currentTimeMillis(); elapsed += n - lastTick; lastTick = n }
    }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(RC.BookBlue.copy(alpha = 0.25f), LocalPal.current.bg))), horizontalAlignment = Alignment.CenterHorizontally) {
        ScreenHeader("Okuma oturumu", back = { if (elapsed > 60_000) finish = true else Nav.back() })
        Spacer(Modifier.height(20.dp))
        Cover(b.cover, b.title, RC.BookBlue, Modifier.size(width = 120.dp, height = 172.dp), 12.dp)
        Text(b.title, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(top = 12.dp), textAlign = TextAlign.Center)
        Text("Sayfa ${b.currentPage}" + if (b.pages > 0) " / ${b.pages}" else "", color = Muted)
        Spacer(Modifier.height(30.dp))
        Ring(((elapsed / 1000) % 60) / 60f, 220.dp, 12.dp, RC.BookBlue, RC.Blue) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Fmt.clock(elapsed), fontWeight = FontWeight.Black, fontSize = 44.sp)
                Text(if (running) "okunuyor" else "duraklatıldı", color = Muted)
            }
        }
        Spacer(Modifier.height(30.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(horizontal = 24.dp)) {
            GhostButton(if (running) "Duraklat" else "Devam", Modifier.weight(1f), if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, RC.BookBlue) { running = !running }
            PrimaryButton("Oturumu bitir", Modifier.weight(1f), Icons.Rounded.Stop, RC.BookBlue) { running = false; finish = true }
        }
        Text("Ekranı açık tutar; telefonu kilitlersen süre durmaz.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
    }
    KeepScreenOn()
    if (finish) {
        var to by remember { mutableStateOf(b.currentPage.toString()) }
        AlertDialog(onDismissRequest = { finish = false }, title = { Text("Oturumu kaydet") },
            text = { Column {
                Text("Süre: ${Fmt.dur((elapsed / 60000).toInt().coerceAtLeast(1))}")
                Spacer(Modifier.height(8.dp))
                Field(to, { to = it.filter(Char::isDigit).take(5) }, "Hangi sayfada bıraktın?", number = true)
                val p = (to.toIntOrNull() ?: b.currentPage) - b.currentPage
                if (p > 0) Text("$p sayfa okudun 👏", color = RC.Green, modifier = Modifier.padding(top = 6.dp))
            } },
            confirmButton = { TextButton(onClick = {
                val toP = to.toIntOrNull() ?: b.currentPage
                Store.addSession(ReadingSession(bookId = b.id, start = startAt, minutes = (elapsed / 60000).toInt().coerceAtLeast(1), fromPage = b.currentPage, toPage = maxOf(toP, b.currentPage)))
                if (toP < b.currentPage) Store.setPage(b.id, toP)
                finish = false; Nav.back(); Snack.show("Oturum kaydedildi")
            }) { Text("Kaydet") } },
            dismissButton = { TextButton(onClick = { finish = false; Nav.back() }) { Text("Kaydetmeden çık") } })
    }
}

@Composable
fun KeepScreenOn() {
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
}
