package com.example.androidapplication

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query


class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RickAndMortyTheme {
                Surface(modifier = androidx.compose.ui.Modifier.fillMaxSize()) {
                    AppRoot()
                }
            }
        }
    }
}

@Composable
fun RickAndMortyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(),
        content = content
    )
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data object Empty : UiState<Nothing>
    data class Error(val message: String) : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
}

data class CharacterResponse(
    val info: PageInfo,
    val results: List<CharacterDto>
)

data class PageInfo(
    val count: Int,
    val pages: Int,
    val next: String?,
    val prev: String?
)

data class CharacterDto(
    val id: Int,
    val name: String,
    val status: String,
    val species: String,
    val type: String,
    val gender: String,
    val origin: LocationDto,
    val location: LocationDto,
    val image: String,
    val episode: List<String>,
    val url: String,
    val created: String
)

data class LocationDto(
    val name: String,
    val url: String
)

interface RickAndMortyApi {
    @GET("character")
    suspend fun getCharacters(@Query("name") name: String? = null): CharacterResponse

    @GET("character/{id}")
    suspend fun getCharacter(@Path("id") id: Int): CharacterDto
}

class CharacterRepository(
    private val api: RickAndMortyApi
) {
    suspend fun getCharacters(query: String): List<CharacterDto> {
        return api.getCharacters(query.ifBlank { null }).results
    }

    suspend fun getCharacter(id: Int): CharacterDto {
        return api.getCharacter(id)
    }
}

class CharactersViewModel : ViewModel() {
    private val api = Retrofit.Builder()
        .baseUrl("https://rickandmortyapi.com/api/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(RickAndMortyApi::class.java)

    private val repository = CharacterRepository(api)

    private val _listState = MutableStateFlow<UiState<List<CharacterDto>>>(UiState.Loading)
    val listState: StateFlow<UiState<List<CharacterDto>>> = _listState.asStateFlow()

    private val _detailState = MutableStateFlow<UiState<CharacterDto>>(UiState.Loading)
    val detailState: StateFlow<UiState<CharacterDto>> = _detailState.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _favorites = MutableStateFlow<Set<Int>>(emptySet())
    val favorites: StateFlow<Set<Int>> = _favorites.asStateFlow()

    private var lastDetailId: Int? = null

    init {
        loadCharacters()
    }

    fun onQueryChange(value: String) {
        _query.value = value
    }

    fun search() {
        loadCharacters()
    }

    fun retryList() {
        loadCharacters()
    }

    fun retryDetail() {
        lastDetailId?.let { loadCharacter(it) }
    }

    fun loadCharacters() {
        viewModelScope.launch {
            _listState.value = UiState.Loading
            kotlinx.coroutines.delay(1000)
            try {
                val data = repository.getCharacters(_query.value.trim())
                _listState.value = if (data.isEmpty()) {
                    UiState.Empty
                } else {
                    UiState.Success(data)
                }
            } catch (e: HttpException) {
                _listState.value = if (e.code() == 404) {
                    UiState.Empty
                } else {
                    UiState.Error("Ошибка сервера: ${e.code()}")
                }
            } catch (e: Exception) {
                _listState.value = UiState.Error("Не удалось загрузить данные")
            }
        }
    }

    fun loadCharacter(id: Int) {
        lastDetailId = id
        viewModelScope.launch {
            _detailState.value = UiState.Loading
            kotlinx.coroutines.delay(1000)
            try {
                val data = repository.getCharacter(id)
                _detailState.value = UiState.Success(data)
            } catch (e: HttpException) {
                _detailState.value = UiState.Error("Ошибка сервера: ${e.code()}")
            } catch (e: Exception) {
                _detailState.value = UiState.Error("Не удалось загрузить детали")
            }
        }
    }

    fun toggleFavorite(id: Int) {
        val current = _favorites.value
        _favorites.value = if (current.contains(id)) {
            current - id
        } else {
            current + id
        }
    }
}

@Composable
fun AppRoot(viewModel: CharactersViewModel = viewModel()) {
    val navController = rememberNavController()
    val listState by viewModel.listState.collectAsState()
    val detailState by viewModel.detailState.collectAsState()
    val query by viewModel.query.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route.orEmpty()

    Scaffold(
        bottomBar = {
            if (!route.startsWith("detail")) {
                NavigationBar {
                    NavigationBarItem(
                        selected = route == "list",
                        onClick = {
                            navController.navigate("list") {
                                popUpTo("list")
                                launchSingleTop = true
                            }
                        },
                        icon = { Text("📋") },
                        label = { Text("List") }
                    )
                    NavigationBarItem(
                        selected = route == "favorites",
                        onClick = {
                            navController.navigate("favorites") {
                                launchSingleTop = true
                            }
                        },
                        icon = { Text("★") },
                        label = { Text("Favourites") }
                    )
                }
            }
        }
    ) { paddingValues ->
        NavHost(
            navController = navController,
            startDestination = "list",
            modifier = androidx.compose.ui.Modifier.padding(paddingValues)
        ) {
            composable("list") {
                CharacterListScreen(
                    state = listState,
                    query = query,
                    favorites = favorites,
                    onQueryChange = viewModel::onQueryChange,
                    onSearchClick = viewModel::search,
                    onRetryClick = viewModel::retryList,
                    onCharacterClick = { id -> navController.navigate("detail/$id") },
                    onFavoriteClick = viewModel::toggleFavorite
                )
            }

            composable("favorites") {
                FavoritesScreen(
                    state = listState,
                    favorites = favorites,
                    onRetryClick = viewModel::retryList,
                    onCharacterClick = { id -> navController.navigate("detail/$id") },
                    onFavoriteClick = viewModel::toggleFavorite
                )
            }

            composable(
                route = "detail/{id}",
                arguments = listOf(navArgument("id") { type = NavType.IntType })
            ) { entry ->
                val id = entry.arguments?.getInt("id") ?: 0
                androidx.compose.runtime.LaunchedEffect(id) {
                    viewModel.loadCharacter(id)
                }
                CharacterDetailScreen(
                    state = detailState,
                    favorites = favorites,
                    onBackClick = { navController.popBackStack() },
                    onRetryClick = viewModel::retryDetail,
                    onFavoriteClick = viewModel::toggleFavorite
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharacterListScreen(
    state: UiState<List<CharacterDto>>,
    query: String,
    favorites: Set<Int>,
    onQueryChange: (String) -> Unit,
    onSearchClick: () -> Unit,
    onRetryClick: () -> Unit,
    onCharacterClick: (Int) -> Unit,
    onFavoriteClick: (Int) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Rick and Morty") })
        }
    ) { paddingValues ->
        Column(
            modifier = androidx.compose.ui.Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
        ) {
            Row(
                modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = androidx.compose.ui.Modifier.weight(1f),
                    label = { Text("Поиск") },
                    singleLine = true
                )
                Button(
                    onClick = onSearchClick,
                    modifier = androidx.compose.ui.Modifier.height(56.dp)
                ) {
                    Text("Search")
                }
            }

            Spacer(modifier = androidx.compose.ui.Modifier.height(16.dp))

            StateContent<List<CharacterDto>>(
                state = state,
                onRetryClick = onRetryClick,
                successContent = { characters ->
                    CharacterList(
                        characters = characters,
                        favorites = favorites,
                        onCharacterClick = onCharacterClick,
                        onFavoriteClick = onFavoriteClick
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    state: UiState<List<CharacterDto>>,
    favorites: Set<Int>,
    onRetryClick: () -> Unit,
    onCharacterClick: (Int) -> Unit,
    onFavoriteClick: (Int) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Favourites") })
        }
    ) { paddingValues ->
        Box(
            modifier = androidx.compose.ui.Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
        ) {
            when (state) {
                UiState.Loading -> LoadingBlock()
                UiState.Empty -> EmptyBlock("Сначала загрузите список персонажей")
                is UiState.Error -> ErrorBlock(
                    message = state.message,
                    onRetryClick = onRetryClick
                )
                is UiState.Success -> {
                    val favoriteCharacters = state.data.filter { favorites.contains(it.id) }
                    if (favoriteCharacters.isEmpty()) {
                        EmptyBlock("Избранных персонажей пока нет")
                    } else {
                        CharacterList(
                            characters = favoriteCharacters,
                            favorites = favorites,
                            onCharacterClick = onCharacterClick,
                            onFavoriteClick = onFavoriteClick
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharacterDetailScreen(
    state: UiState<CharacterDto>,
    favorites: Set<Int>,
    onBackClick: () -> Unit,
    onRetryClick: () -> Unit,
    onFavoriteClick: (Int) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Detail") })
        }
    ) { paddingValues ->
        Column(
            modifier = androidx.compose.ui.Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
        ) {
            Button(onClick = onBackClick) {
                Text("Back")
            }

            Spacer(modifier = androidx.compose.ui.Modifier.height(16.dp))

            when (state) {
                UiState.Loading -> LoadingBlock()
                UiState.Empty -> EmptyBlock("Детали не найдены")
                is UiState.Error -> ErrorBlock(
                    message = state.message,
                    onRetryClick = onRetryClick
                )
                is UiState.Success -> {
                    val character = state.data
                    CharacterDetailCard(
                        character = character,
                        isFavorite = favorites.contains(character.id),
                        onFavoriteClick = { onFavoriteClick(character.id) }
                    )
                }
            }
        }
    }
}

@Composable
fun <T> StateContent(
    state: UiState<T>,
    onRetryClick: () -> Unit,
    successContent: @Composable (T) -> Unit
) {
    when (state) {
        UiState.Loading -> LoadingBlock()
        UiState.Empty -> EmptyBlock("Ничего не найдено")
        is UiState.Error -> ErrorBlock(
            message = state.message,
            onRetryClick = onRetryClick
        )
        is UiState.Success -> successContent(state.data)
    }
}

@Composable
fun CharacterList(
    characters: List<CharacterDto>,
    favorites: Set<Int>,
    onCharacterClick: (Int) -> Unit,
    onFavoriteClick: (Int) -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        items(characters) { character ->
            CharacterCard(
                character = character,
                isFavorite = favorites.contains(character.id),
                onCharacterClick = { onCharacterClick(character.id) },
                onFavoriteClick = { onFavoriteClick(character.id) }
            )
        }
    }
}

@Composable
fun CharacterCard(
    character: CharacterDto,
    isFavorite: Boolean,
    onCharacterClick: () -> Unit,
    onFavoriteClick: () -> Unit
) {
    Card(
        modifier = androidx.compose.ui.Modifier
            .fillMaxWidth()
            .clickable { onCharacterClick() },
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = androidx.compose.ui.Modifier.padding(16.dp)
        ) {
            Row(
                modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = androidx.compose.ui.Modifier.weight(1f)
                ) {
                    Text(
                        text = character.name,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(modifier = androidx.compose.ui.Modifier.height(4.dp))
                    Text(text = "${character.species} • ${character.status}")
                }

                Button(onClick = onFavoriteClick) {
                    Text(if (isFavorite) "★" else "☆")
                }
            }

            Spacer(modifier = androidx.compose.ui.Modifier.height(8.dp))

            Row {
                AssistChip(
                    onClick = {},
                    label = { Text(character.gender) }
                )
                Spacer(modifier = androidx.compose.ui.Modifier.width(8.dp))
                AssistChip(
                    onClick = {},
                    label = { Text("ID ${character.id}") }
                )
            }
        }
    }
}

@Composable
fun CharacterDetailCard(
    character: CharacterDto,
    isFavorite: Boolean,
    onFavoriteClick: () -> Unit
) {
    Card(
        modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = androidx.compose.ui.Modifier.padding(16.dp)
        ) {
            Row(
                modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = character.name,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = androidx.compose.ui.Modifier.weight(1f)
                )

                Button(onClick = onFavoriteClick) {
                    Text(if (isFavorite) "★" else "☆")
                }
            }

            Spacer(modifier = androidx.compose.ui.Modifier.height(16.dp))

            DetailRow("Status", character.status)
            DetailRow("Species", character.species)
            DetailRow("Type", character.type.ifBlank { "Unknown" })
            DetailRow("Gender", character.gender)
            DetailRow("Origin", character.origin.name)
            DetailRow("Location", character.location.name)
            DetailRow("Episodes", character.episode.size.toString())
            DetailRow("Image URL", character.image)
        }
    }
}

@Composable
fun DetailRow(title: String, value: String) {
    Column(
        modifier = androidx.compose.ui.Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

@Composable
fun LoadingBlock() {
    Column(
        modifier = androidx.compose.ui.Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator()
        Spacer(modifier = androidx.compose.ui.Modifier.height(12.dp))
        Text("Загрузка...")
    }
}

@Composable
fun ErrorBlock(
    message: String,
    onRetryClick: () -> Unit
) {
    Box(
        modifier = androidx.compose.ui.Modifier.fillMaxSize(),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Column(
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = androidx.compose.ui.Modifier.height(12.dp))
            Button(onClick = onRetryClick) {
                Text("Retry")
            }
        }
    }
}

@Composable
fun EmptyBlock(message: String) {
    Box(
        modifier = androidx.compose.ui.Modifier.fillMaxSize(),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium
        )
    }
}