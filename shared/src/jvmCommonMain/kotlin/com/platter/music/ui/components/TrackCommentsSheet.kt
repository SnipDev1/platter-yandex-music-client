package com.platter.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.platter.music.data.api.TrackCommentDto
import com.platter.music.domain.model.Track
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.PlatterStrings
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.platterSlowMarquee
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val MAX_TRACK_COMMENT_LENGTH = 500

@Composable
internal fun TrackCommentsSheet(
    track: Track,
    comments: List<TrackCommentDto>,
    myUid: Long?,
    strings: PlatterStrings,
    isLoading: Boolean,
    onPostComment: suspend (String) -> Result<TrackCommentDto>,
    onDeleteComment: suspend (Long) -> Result<Unit>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var draft by remember(track.id) { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var deletingId by remember { mutableStateOf<Long?>(null) }

    val sheetSwipe = rememberVerticalSheetSwipeState(
        isAtTop = { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 },
        isScrollInProgress = { listState.isScrollInProgress },
        onDismiss = onDismiss,
    )

    fun submitComment() {
        val clean = draft.trim()
        if (clean.isEmpty() || isSending) return
        isSending = true
        scope.launch {
            val res = onPostComment(clean)
            if (res.isSuccess) {
                draft = ""
                if (comments.isNotEmpty()) {
                    listState.animateScrollToItem(0)
                }
            }
            isSending = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (deckColors.isDark) 0.56f else 0.34f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .nestedScroll(sheetSwipe.nestedScrollConnection)
                .onSizeChanged { sheetSwipe.sheetHeightPx = it.height.toFloat() }
                .graphicsLayer { translationY = sheetSwipe.dragOffsetY.value.roundToInt().toFloat() }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .liquidGlass(
                    cornerRadius = 28.dp,
                    isDark = deckColors.isDark,
                    strong = true,
                    useContentBackdrop = true,
                    blurRadius = 22.dp,
                )
                .padding(top = 10.dp, bottom = 12.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 320.dp, max = 560.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(sheetSwipe.handleDragModifier)
                        .padding(bottom = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colorScheme.onSurface.copy(alpha = 0.24f)),
                    )
                }

                // Header with track info + close
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colorScheme.onSurface.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val coverUrl = track.coverUrl(200)
                        if (coverUrl != null) {
                            AsyncImage(
                                model = coverUrl,
                                contentDescription = strings.coverDesc,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Album,
                                contentDescription = null,
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (comments.isNotEmpty()) {
                                "${strings.trackCommentsTitle} (${comments.size})"
                            } else {
                                strings.trackCommentsTitle
                            },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Text(
                            text = "${track.title} — ${track.artists}",
                            fontSize = 13.sp,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.platterSlowMarquee(),
                        )
                    }

                    GlassCircleButton(
                        onClick = onDismiss,
                        size = 34.dp,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.close,
                            tint = colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                HorizontalDivider(
                    color = colorScheme.onSurface.copy(alpha = 0.09f),
                    modifier = Modifier.padding(top = 12.dp),
                )

                // Comments list
                Box(
                    modifier = Modifier
                        .weight(1f, fill = true)
                        .fillMaxWidth(),
                ) {
                    when {
                        isLoading && comments.isEmpty() -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }

                        comments.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.size(34.dp),
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = strings.trackCommentsEmptyHint,
                                    fontSize = 14.sp,
                                    color = colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        else -> {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(comments, key = { it.id }) { comment ->
                                    val canDelete = comment.canDelete || (myUid != null && comment.authorUid == myUid)
                                    TrackCommentRow(
                                        comment = comment,
                                        canDelete = canDelete,
                                        isDeleting = deletingId == comment.id,
                                        deleteDesc = strings.delete,
                                        onDelete = {
                                            if (deletingId != null) return@TrackCommentRow
                                            deletingId = comment.id
                                            scope.launch {
                                                onDeleteComment(comment.id)
                                                deletingId = null
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(
                    color = colorScheme.onSurface.copy(alpha = 0.09f),
                    modifier = Modifier.padding(bottom = 10.dp),
                )

                // Composer row
                TrackCommentComposerBar(
                    draft = draft,
                    onDraftChange = { next ->
                        draft = if (next.length <= MAX_TRACK_COMMENT_LENGTH) next else next.take(MAX_TRACK_COMMENT_LENGTH)
                    },
                    placeholder = strings.trackCommentPlaceholder,
                    isSending = isSending,
                    onSubmit = ::submitComment,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                )
            }
        }
    }
}

@Composable
internal fun QuickTrackCommentDialog(
    track: Track,
    commentsCount: Int,
    strings: PlatterStrings,
    onPostComment: suspend (String) -> Result<TrackCommentDto>,
    onOpenAllComments: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    var draft by remember(track.id) { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }

    LaunchedEffect(track.id) {
        focusRequester.requestFocus()
    }

    fun submit() {
        val clean = draft.trim()
        if (clean.isEmpty() || isSending) return
        isSending = true
        scope.launch {
            val res = onPostComment(clean)
            isSending = false
            if (res.isSuccess) {
                onDismiss()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .widthIn(max = 440.dp)
                .liquidGlass(
                    cornerRadius = 24.dp,
                    isDark = deckColors.isDark,
                    strong = true,
                    useContentBackdrop = false,
                )
                .padding(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.trackCommentLeaveTitle,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                        )
                        Text(
                            text = "${track.title} — ${track.artists}",
                            fontSize = 12.sp,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    GlassCircleButton(
                        onClick = onDismiss,
                        size = 32.dp,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.close,
                            tint = colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                TrackCommentComposerBar(
                    draft = draft,
                    onDraftChange = { next ->
                        draft = if (next.length <= MAX_TRACK_COMMENT_LENGTH) next else next.take(MAX_TRACK_COMMENT_LENGTH)
                    },
                    placeholder = strings.trackCommentPlaceholder,
                    isSending = isSending,
                    onSubmit = ::submit,
                    focusRequester = focusRequester,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenAllComments()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubbleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (commentsCount > 0) {
                                "${strings.trackCommentsTitle} ($commentsCount)"
                            } else {
                                strings.trackCommentsTitle
                            },
                            fontSize = 13.sp,
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text(text = strings.cancel, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackCommentRow(
    comment: TrackCommentDto,
    canDelete: Boolean,
    isDeleting: Boolean,
    deleteDesc: String,
    onDelete: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val displayAuthor = comment.authorName.ifBlank {
        comment.authorHandle?.let { "@$it" } ?: "#${comment.authorUid}"
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.onSurface.copy(alpha = 0.06f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            FriendInitialsAvatar(
                displayName = displayAuthor,
                avatarUrl = comment.authorAvatarUrl,
                isOnline = false,
                sizeDp = 34,
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = displayAuthor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (comment.createdAtMs > 0L) {
                        Text(
                            text = formatChatTimestamp(comment.createdAtMs),
                            fontSize = 11.sp,
                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        )
                    }
                }
                Text(
                    text = comment.body,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    color = colorScheme.onSurface.copy(alpha = 0.94f),
                )
            }
            if (canDelete) {
                IconButton(
                    onClick = onDelete,
                    enabled = !isDeleting,
                    modifier = Modifier.size(30.dp),
                ) {
                    if (isDeleting) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = deleteDesc,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackCommentComposerBar(
    draft: String,
    onDraftChange: (String) -> Unit,
    placeholder: String,
    isSending: Boolean,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val canSend = draft.trim().isNotEmpty() && !isSending
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colorScheme.onSurface.copy(alpha = 0.08f),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 34.dp),
            ) {
                if (draft.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = 14.sp,
                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    maxLines = 4,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = colorScheme.onSurface,
                        fontSize = 14.sp,
                    ),
                    cursorBrush = SolidColor(colorScheme.primary),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send,
                    ),
                    keyboardActions = KeyboardActions(onSend = { if (canSend) onSubmit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            GlassCircleButton(
                onClick = onSubmit,
                enabled = canSend,
                size = 34.dp,
                tint = if (canSend) colorScheme.primary.copy(alpha = 0.85f) else Color.Transparent,
            ) {
                if (isSending) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = colorScheme.onPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        tint = if (canSend) colorScheme.onPrimary else colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
