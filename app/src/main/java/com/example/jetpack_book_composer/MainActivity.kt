package com.example.jetpack_book_composer

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import coil.compose.AsyncImage
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query


class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

@Composable
fun App() {
    val nav = rememberNavController()

    MaterialTheme {
        NavHost(nav, startDestination = "home") {

            composable("home") {
                HomeScreen(
                    onBookClick = { book ->
                        nav.navigate("details/${book.id}/${book.title}/${book.author}/${book.coverId ?: -1}")
                    },
                    onFavoritesClick = { nav.navigate("favorites") }
                )
            }

            composable("favorites") {
                FavoritesScreen(nav)
            }

            composable(
                "details/{id}/{title}/{author}/{coverId}",
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType },
                    navArgument("title") { type = NavType.StringType },
                    navArgument("author") { type = NavType.StringType },
                    navArgument("coverId") { type = NavType.IntType }
                )
            ) {
                BookDetailScreen(
                    nav = nav,
                    id = it.arguments!!.getString("id")!!,
                    title = it.arguments!!.getString("title")!!,
                    author = it.arguments!!.getString("author")!!,
                    coverId = it.arguments!!.getInt("coverId")
                )
            }
        }
    }
}

data class BooksResponse(val works: List<BookApi>)
data class BookApi(val key: String, val title: String, val authors: List<Author>?, val cover_id: Int?)
data class Author(val name: String)
data class BookUi(val id: String, val title: String, val author: String, val coverId: Int?)
data class WorkDetail(
    val title: String?,
    val description: Any?,
    val first_publish_date: String?,
    val number_of_pages: Int?,
    val covers: List<Int>?,
    val authors: List<Author>?
)

interface OpenLibraryApi {
    @GET("subjects/fiction.json")
    suspend fun getBooks(@Query("limit") limit: Int = 20): BooksResponse

    @GET("works/{id}.json")
    suspend fun getWork(@Path("id") id: String): WorkDetail
}

val api: OpenLibraryApi = Retrofit.Builder()
    .baseUrl("https://openlibrary.org/")
    .addConverterFactory(GsonConverterFactory.create())
    .build()
    .create(OpenLibraryApi::class.java)

@Composable
fun HomeScreen(onBookClick: (BookUi) -> Unit, onFavoritesClick: () -> Unit) {
    var books by remember { mutableStateOf<List<BookUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val response = api.getBooks()
        books = response.works.map {
            BookUi(
                id = it.key.removePrefix("/works/"),
                title = it.title,
                author = it.authors?.firstOrNull()?.name ?: "null",
                coverId = it.cover_id
            )
        }
        loading = false
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Button(onClick = onFavoritesClick, modifier = Modifier.fillMaxWidth()) {
            Text("★")
        }
        Spacer(Modifier.height(12.dp))

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }

        LazyColumn {
            items(books) { book ->
                BookItem(book) { onBookClick(book) }
            }
        }
    }
}

@Composable
fun BookItem(book: BookUi, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 8.dp)
    ) {
        AsyncImage(
            model = book.coverId?.let { "https://covers.openlibrary.org/b/id/${it}-M.jpg" },
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            placeholder = null
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(book.title, style = MaterialTheme.typography.titleMedium)
            Text(book.author)
        }
    }
}

@Composable
fun BookDetailScreen(nav: NavHostController, id: String, title: String, author: String, coverId: Int) {
    val context = LocalContext.current
    val favs = remember { FavoritesManager(context) }

    var detail by remember { mutableStateOf<WorkDetail?>(null) }
    var isFav by remember { mutableStateOf(favs.isFavorite(id)) }

    LaunchedEffect(id) { detail = api.getWork(id) }

    Box(Modifier.fillMaxSize().padding(16.dp)) {
        Column(Modifier.fillMaxSize().padding(bottom = 80.dp)) {
            Button(onClick = { nav.popBackStack() }) { Text("Back") }
            Spacer(Modifier.height(12.dp))

            AsyncImage(
                model = detail?.covers?.firstOrNull()?.let { "https://covers.openlibrary.org/b/id/${it}-L.jpg" }
                    ?: if (coverId != -1) "https://covers.openlibrary.org/b/id/${coverId}-L.jpg" else null,
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().height(260.dp)
            )

            Spacer(Modifier.height(16.dp))
            Text(detail?.title ?: title, style = MaterialTheme.typography.headlineSmall)
            Text(detail?.authors?.firstOrNull()?.name ?: author)
            Spacer(Modifier.height(8.dp))
            Text("Rok wydania: ${detail?.first_publish_date ?: "null"}")
            Text("Liczba stron: ${detail?.number_of_pages ?: "null"}")
            Spacer(Modifier.height(12.dp))

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Text(when (val d = detail?.description) {
                    is String -> d
                    is Map<*, *> -> d["value"].toString()
                    else -> "null"
                })
            }
        }

        FloatingActionButton(
            onClick = {
                if (isFav) favs.removeFavorite(id) else favs.addFavorite(id)
                isFav = !isFav
            },
            modifier = Modifier.align(Alignment.BottomEnd)
        ) { Text(if (isFav) "★" else "☆") }
    }
}

/* ---------------- FAVORITES ---------------- */

@Composable
fun FavoritesScreen(nav: NavHostController) {
    val context = LocalContext.current
    val favs = remember { FavoritesManager(context) }

    var books by remember { mutableStateOf<List<BookUi>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val ids = favs.getFavorites().toList()
        books = coroutineScope {
            ids.map { id ->
                async {
                    val work = api.getWork(id)
                    BookUi(
                        id = id,
                        title = work.title ?: "null",
                        author = work.authors?.firstOrNull()?.name ?: "null",
                        coverId = work.covers?.firstOrNull()
                    )
                }
            }.awaitAll()
        }
        loading = false
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Button(onClick = { nav.popBackStack() }) { Text("Back") }
        Spacer(Modifier.height(12.dp))

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return
        }

        if (books.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Brak ksiązek")
            }
            return
        }

        LazyColumn {
            items(books) { book ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        nav.navigate("details/${book.id}/${book.title}/${book.author}/${book.coverId ?: -1}")
                    }.padding(8.dp)
                ) {
                    Text(book.title, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(8.dp))
                    Text("(${book.author})")
                }
            }
        }
    }
}

class FavoritesManager(context: Context) {
    private val prefs = context.getSharedPreferences("favorites", Context.MODE_PRIVATE)

    fun addFavorite(id: String) {
        prefs.edit().putStringSet("ids", getFavorites() + id).apply()
    }

    fun removeFavorite(id: String) {
        prefs.edit().putStringSet("ids", getFavorites() - id).apply()
    }

    fun isFavorite(id: String) = getFavorites().contains(id)

    fun getFavorites(): Set<String> =
        prefs.getStringSet("ids", emptySet()) ?: emptySet()
}