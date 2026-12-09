package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ChatMessage
import com.example.data.GoVintoRepository
import com.example.data.Listing
import com.example.data.PriceFormat
import com.example.data.UserSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One row in the Messages tab: a Firestore chat room plus its listing (when known). */
data class ChatConversation(
    val roomId: String,
    val listingCloudId: String,
    val listing: Listing?,
    val titleEn: String,
    val titleHi: String
)

class ReadyMarketplaceViewModel(application: Application, private val repository: GoVintoRepository) : AndroidViewModel(application) {
    val userSession: StateFlow<UserSession> = repository.userSession.map { it ?: UserSession() }.stateIn(viewModelScope, SharingStarted.Eagerly, UserSession())
    val listings: StateFlow<List<Listing>> = repository.allListings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val search = MutableStateFlow("")
    val category = MutableStateFlow("All")
    private val _screen = MutableStateFlow("home")
    val screen: StateFlow<String> = _screen.asStateFlow()
    private val _detailId = MutableStateFlow<Int?>(null)
    val detailId: StateFlow<Int?> = _detailId.asStateFlow()
    val detail: StateFlow<Listing?> = _detailId.flatMapLatest { id -> if (id == null) flowOf(null) else repository.getListingById(id) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    private val _chatId = MutableStateFlow<Int?>(null)
    val chatId: StateFlow<Int?> = _chatId.asStateFlow()
    val chatListing: StateFlow<Listing?> = _chatId.flatMapLatest { id -> if (id == null) flowOf(null) else repository.getListingById(id) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val messages: StateFlow<List<ChatMessage>> = _chatId.flatMapLatest { id -> if (id == null) flowOf<List<ChatMessage>>(emptyList()) else repository.getChatMessages(id) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val filteredListings: StateFlow<List<Listing>> = combine(listings, search, category) { all, q, cat -> all.filter { item -> (cat == "All" || item.category == cat) && (q.isBlank() || listOf(item.titleEn, item.titleHi, item.descEn, item.descHi).any { it.contains(q, true) }) } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sellTitle = MutableStateFlow("")
    val sellTitleHi = MutableStateFlow("")
    val sellPrice = MutableStateFlow("")
    val sellDescription = MutableStateFlow("")
    val sellDescriptionHi = MutableStateFlow("")
    val sellCategory = MutableStateFlow("Clothes")
    val sellImageUri = MutableStateFlow("")
    val sellError = MutableStateFlow("")
    val sellSuccess = MutableStateFlow("")
    val sellLoading = MutableStateFlow(false)
    val authError = MutableStateFlow("")
    val authLoading = MutableStateFlow(false)
    /** Last cloud-sync problem, shown on Home. Never swallowed silently. */
    val syncError = MutableStateFlow("")
    /** Chat problems (room could not be opened, message could not be sent). */
    val chatError = MutableStateFlow("")
    val conversations = MutableStateFlow<List<ChatConversation>>(emptyList())
    private val _chatRoomId = MutableStateFlow<String?>(null)
    val chatRoomId: StateFlow<String?> = _chatRoomId.asStateFlow()
    /** True when the last sync page was full, so an older page may exist. */
    val hasMoreListings = MutableStateFlow(false)
    private var chatListenerJob: Job? = null

    init {
        viewModelScope.launch { refreshListings() }
    }

    /** Loads the latest page from Firestore into Room. Errors are surfaced, not swallowed. */
    suspend fun refreshListings() {
        try {
            val count = repository.syncListingsFromCloud()
            hasMoreListings.value = count >= 50
            syncError.value = ""
        } catch (e: Exception) {
            syncError.value = "लिस्टिंग अपडेट नहीं हो सकी: ${e.message ?: "Network/Firebase error"}"
        }
    }

    fun retrySync() = viewModelScope.launch { refreshListings() }

    fun loadMoreListings() = viewModelScope.launch {
        val oldest = listings.value.minOfOrNull { it.createdAt } ?: return@launch
        try {
            val count = repository.syncListingsFromCloud(afterCreatedAt = oldest)
            hasMoreListings.value = count >= 50
        } catch (e: Exception) {
            syncError.value = "और लिस्टिंग लोड नहीं हो सकी: ${e.message ?: "Network/Firebase error"}"
        }
    }

    fun clearSyncError() { syncError.value = "" }
    fun clearChatError() { chatError.value = "" }

    fun chooseLanguage(lang: String) = viewModelScope.launch { repository.saveUserSession(userSession.value.copy(selectedLanguage = lang)) }

    // NOTE: there is deliberately no manual name/email sign-in. Only Google Sign-In
    // creates a Firebase user, and publishing a listing requires that user — a manual
    // login used to let people in and then fail at Sell with "Google login required".

    fun signInWithGoogle(context: Context) {
        if (authLoading.value) return
        authError.value = ""
        authLoading.value = true
        viewModelScope.launch {
            try {
                val result = GoogleAuthHelper(context).signIn()
                result.onSuccess { user ->
                    val name = user.displayName?.trim().orEmpty().ifBlank { "GoVinto User" }
                    val email = user.email.orEmpty()
                    val photo = user.photoUrl?.toString().orEmpty()
                    viewModelScope.launch {
                        repository.saveUserSession(userSession.value.copy(displayName = name, email = email, photoUrl = photo, isLoggedIn = true))
                        refreshListings()
                    }
                }.onFailure { e -> authError.value = e.message ?: "Google sign-in failed" }
            } finally {
                authLoading.value = false
            }
        }
    }

    fun signOut() = viewModelScope.launch {
        stopChatListener()
        try { com.google.firebase.auth.FirebaseAuth.getInstance().signOut() } catch (_: Exception) {}
        // Keep the chosen language: signing out must not force language selection again.
        repository.saveUserSession(UserSession(selectedLanguage = userSession.value.selectedLanguage))
        _screen.value = "home"
        _detailId.value = null
        _chatId.value = null
        _chatRoomId.value = null
    }

    fun setScreen(value: String) {
        _screen.value = value
        if (value != "home") _detailId.value = null
        if (value != "messages") {
            _chatId.value = null
            _chatRoomId.value = null
            stopChatListener()
        }
        if (value == "messages") loadConversations()
        if (value == "sell") {
            sellError.value = ""
            sellSuccess.value = ""
        }
    }

    fun openDetail(id: Int) { _detailId.value = id }
    fun closeDetail() { _detailId.value = null }

    fun openChat(listing: Listing) {
        clearChatError()
        if (listing.cloudId.isBlank()) {
            chatError.value = "इस लिस्टिंग के लिए चैट उपलब्ध नहीं है।"
            return
        }
        viewModelScope.launch {
            try {
                val roomId = repository.openChatRoom(listing)
                startChat(listing, roomId)
            } catch (e: Exception) {
                chatError.value = e.message ?: "Chat could not be opened"
            }
        }
    }

    /** Opens a conversation from the Messages tab (the listing may need a sync first). */
    fun openConversation(conversation: ChatConversation) {
        clearChatError()
        viewModelScope.launch {
            try {
                repository.syncListingsFromCloud()
                val listing = repository.getListingByCloudId(conversation.listingCloudId)
                if (listing == null) {
                    chatError.value = "यह लिस्टिंग अब उपलब्ध नहीं है।"
                } else {
                    startChat(listing, conversation.roomId)
                }
            } catch (e: Exception) {
                chatError.value = "चैट नहीं खुल सकी: ${e.message ?: "Network/Firebase error"}"
            }
        }
    }

    private fun startChat(listing: Listing, roomId: String) {
        stopChatListener()
        _chatId.value = listing.id
        _chatRoomId.value = roomId
        _screen.value = "messages"
        _detailId.value = null
        chatListenerJob = viewModelScope.launch {
            try {
                // Activate the flow: its onEach in the repository caches
                // each batch in Room, and the UI reads messages from Room.
                repository.chatMessagesFlow(roomId, listing).collect { }
            } catch (e: Exception) {
                chatError.value = "संदेश अपडेट नहीं हो सके: ${e.message ?: "Network/Firebase error"}"
            }
        }
    }

    private fun stopChatListener() {
        chatListenerJob?.cancel()
        chatListenerJob = null
    }

    fun closeChat() {
        stopChatListener()
        _chatId.value = null
        _chatRoomId.value = null
    }

    fun loadConversations() = viewModelScope.launch {
        try {
            val rooms = repository.listChatRooms()
            conversations.value = rooms.map { room ->
                val listing = repository.getListingByCloudId(room.listingCloudId)
                ChatConversation(
                    roomId = room.roomId,
                    listingCloudId = room.listingCloudId,
                    listing = listing,
                    titleEn = listing?.titleEn ?: room.listingTitleEn,
                    titleHi = listing?.titleHi ?: room.listingTitleHi
                )
            }
        } catch (e: Exception) {
            chatError.value = "चैट सूची लोड नहीं हो सकी: ${e.message ?: "Network/Firebase error"}"
        }
    }

    fun sendMessage(text: String) {
        val listing = chatListing.value ?: return
        val roomId = _chatRoomId.value ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            try {
                repository.sendChatMessage(roomId, listing, text)
            } catch (e: Exception) {
                chatError.value = "संदेश नहीं भेजा जा सका: ${e.message ?: "Network/Firebase error"}"
            }
        }
    }

    fun postListing() {
        if (sellLoading.value) return
        sellError.value = ""
        sellSuccess.value = ""
        val title = sellTitle.value.trim()
        val titleHi = sellTitleHi.value.trim()
        val pricePaise = PriceFormat.parseRupeesToPaise(sellPrice.value)
        val desc = sellDescription.value.trim()
        val descHi = sellDescriptionHi.value.trim()
        if (title.length < 3) { sellError.value = "कृपया सही उत्पाद नाम लिखें।"; return }
        if (pricePaise == null) { sellError.value = "कृपया सही कीमत दर्ज करें। (जैसे 750 या 99.50)"; return }
        if (desc.length < 10) { sellError.value = "विवरण कम से कम 10 अक्षरों का रखें।"; return }

        sellLoading.value = true
        viewModelScope.launch {
            try {
                val name = userSession.value.displayName.trim().ifBlank { "GoVinto User" }
                repository.publishListing(
                    Listing(
                        category = sellCategory.value,
                        titleEn = title,
                        titleHi = titleHi,
                        pricePaise = pricePaise,
                        descEn = desc,
                        descHi = descHi,
                        sellerNameEn = name,
                        sellerNameHi = name,
                        // No rating yet: a new seller shows "New seller", never a fake 5.0.
                        sellerRating = 0f,
                        isUploadedByUser = true,
                        customImageUri = sellImageUri.value,
                        createdAt = System.currentTimeMillis()
                    )
                )
                sellTitle.value = ""
                sellTitleHi.value = ""
                sellPrice.value = ""
                sellDescription.value = ""
                sellDescriptionHi.value = ""
                sellImageUri.value = ""
                sellSuccess.value = "लिस्टिंग ऑनलाइन प्रकाशित हो गई।"
                _screen.value = "home"
            } catch (e: Exception) {
                sellError.value = "लिस्टिंग ऑनलाइन सेव नहीं हो सकी: ${e.message ?: "Network/Firebase error"}"
            } finally {
                sellLoading.value = false
            }
        }
    }

    fun deleteListing(item: Listing) = viewModelScope.launch {
        try { repository.deleteListing(item) } catch (e: Exception) { syncError.value = "लिस्टिंग हटाई नहीं जा सकी: ${e.message ?: "Network/Firebase error"}" }
    }

    fun toggleSold(item: Listing) = viewModelScope.launch {
        try { repository.toggleSold(item) } catch (e: Exception) { syncError.value = "स्टेटस बदला नहीं जा सका: ${e.message ?: "Network/Firebase error"}" }
    }
}

class ReadyMarketplaceViewModelFactory(private val application: Application, private val repository: GoVintoRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ReadyMarketplaceViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST") return ReadyMarketplaceViewModel(application, repository) as T
        }
        error("Unknown ViewModel class")
    }
}
