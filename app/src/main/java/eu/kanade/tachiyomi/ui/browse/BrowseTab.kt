package eu.kanade.tachiyomi.ui.browse

import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.util.Tab
import eu.kanade.presentation.yomikku.YomikkuDiscoverBanner
import eu.kanade.presentation.yomikku.YomikkuFeaturedItem
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.connections.discord.DiscordRPCService
import eu.kanade.tachiyomi.data.connections.discord.DiscordScreen
import eu.kanade.tachiyomi.ui.browse.feed.FeedScreenModel
import eu.kanade.tachiyomi.ui.browse.feed.feedTab
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import tachiyomi.core.common.util.lang.launchIO

data object BrowseTab : Tab {
    @Suppress("unused")
    private fun readResolve(): Any = BrowseTab

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_browse_enter)
            return TabOptions(
                index = 3u,
                title = "Discovery",
                icon = rememberAnimatedVectorPainter(image, isSelected),
            )
        }

    override suspend fun onReselect(navigator: Navigator) {
        navigator.push(GlobalSearchScreen())
    }

    private val switchToExtensionTabChannel = Channel<Unit>(1, BufferOverflow.DROP_OLDEST)

    fun showExtension() {
        switchToExtensionTabChannel.trySend(Unit)
    }

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        var discoverQuery by remember { mutableStateOf("") }

        val feedScreenModel = rememberScreenModel { FeedScreenModel() }
        val feedState by feedScreenModel.state.collectAsState()
        val bulkFavoriteScreenModel = rememberScreenModel { BulkFavoriteScreenModel() }

        val featuredCandidates = remember(feedState.items) {
            feedState.items
                .orEmpty()
                .flatMap { feedItem ->
                    val sourceLabel = feedItem.source?.name.orEmpty()
                    feedItem.results.orEmpty().map { manga ->
                        YomikkuFeaturedItem(
                            id = manga.id,
                            title = manga.title,
                            coverUrl = manga.thumbnailUrl,
                            sourceLabel = sourceLabel,
                        )
                    }
                }
        }
        val featuredItem = remember(featuredCandidates) {
            featuredCandidates.randomOrNull()
        }

        val discoveryFeed = feedTab(
            feedScreenModel,
            bulkFavoriteScreenModel,
        )
        val snackbarHostState = remember { SnackbarHostState() }

        Column {
            YomikkuDiscoverBanner(
                query = discoverQuery,
                onQueryChange = { discoverQuery = it },
                onSearch = { navigator.push(GlobalSearchScreen(searchQuery = it)) },
                featured = featuredItem,
                onFeaturedClick = { navigator.push(MangaScreen(it.id)) },
            )
            discoveryFeed.content(
                PaddingValues(),
                snackbarHostState,
            )
        }

        LaunchedEffect(Unit) {
            (context as? MainActivity)?.ready = true

            // AM (DISCORD) -->
            with(DiscordRPCService) {
                discordScope.launchIO { setScreen(context, DiscordScreen.BROWSE) }
            }
            // <-- AM (DISCORD)
        }
    }
}
