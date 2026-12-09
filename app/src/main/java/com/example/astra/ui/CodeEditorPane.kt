package com.example.astra.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.astra.autocomplete.CompletionItem
import com.example.astra.editor.EditorTabState
import com.example.astra.settings.EditorSettings
import com.example.ui.theme.AstraTheme
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private val PROGRAMMING_SYMBOLS =
  listOf(
    "Tab",
    "{",
    "}",
    "(",
    ")",
    "[",
    "]",
    ";",
    ":",
    "\"",
    "'",
    "=",
    "+",
    "-",
    "*",
    "/",
    "<",
    ">",
    "!",
    "&",
    "|",
    ".",
    ",",
    "_",
    "\\",
  )

@Composable
fun CodeEditorPane(
  tab: EditorTabState?,
  settings: EditorSettings,
  zoomBadgeVisible: Boolean,
  showFindReplaceBar: Boolean,
  showReplaceRow: Boolean,
  findQuery: String,
  replaceQuery: String,
  findCaseSensitive: Boolean,
  completionItems: List<CompletionItem>,
  selectedCompletionIndex: Int,
  showCompletions: Boolean,
  pendingScrollToOffset: Pair<String, Int>?,
  modifier: Modifier = Modifier,
  onValueChange: (TextFieldValue) -> Unit,
  onInsertSymbol: (String) -> Unit,
  onPinchZoomChange: (Int, Boolean) -> Unit,
  onPinchZoomEnd: () -> Unit,
  onFindQueryChange: (String) -> Unit,
  onReplaceQueryChange: (String) -> Unit,
  onToggleFindCase: () -> Unit,
  onFindNext: () -> Unit,
  onFindPrev: () -> Unit,
  onToggleReplaceRow: () -> Unit,
  onReplaceCurrent: () -> Unit,
  onReplaceAll: () -> Unit,
  onCloseFindBar: () -> Unit,
  onApplyCompletion: (CompletionItem) -> Unit,
  onMoveCompletion: (Int) -> Unit,
  onDismissCompletions: () -> Unit,
  onConsumePendingScroll: () -> Unit,
  onNewUntitledTab: () -> Unit,
) {
  val palette = AstraTheme.palette

  if (tab == null) {
    Box(
      modifier = modifier.fillMaxSize().background(palette.editorBg),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "ASTRA EDITOR",
          color = palette.textMuted,
          fontFamily = JetBrainsMonoFontFamily,
          fontSize = 14.sp,
        )
        Text(
          text = "Selecione um arquivo no painel lateral ou crie uma nova aba.",
          color = palette.textSecondary,
          fontFamily = InterFontFamily,
          fontSize = 12.sp,
        )
        Box(
          modifier =
            Modifier.background(palette.surfaceElevated)
              .border(1.dp, palette.borderStrong)
              .clickable(onClick = onNewUntitledTab)
              .padding(horizontal = 12.dp, vertical = 6.dp)
              .testTag("empty_new_file_button"),
        ) {
          Text(
            text = "Novo arquivo",
            color = palette.textPrimary,
            fontFamily = InterFontFamily,
            fontSize = 11.sp,
          )
        }
      }
    }
    return
  }

  Column(modifier = modifier.fillMaxSize().background(palette.editorBg)) {
    if (showFindReplaceBar) {
      FindReplaceBar(
        findQuery = findQuery,
        replaceQuery = replaceQuery,
        showReplaceRow = showReplaceRow,
        caseSensitive = findCaseSensitive,
        matchCount = tab.searchMatches.size,
        activeMatchIndex = tab.activeSearchIndex,
        onFindQueryChange = onFindQueryChange,
        onReplaceQueryChange = onReplaceQueryChange,
        onToggleCase = onToggleFindCase,
        onFindPrev = onFindPrev,
        onFindNext = onFindNext,
        onToggleReplaceRow = onToggleReplaceRow,
        onReplaceCurrent = onReplaceCurrent,
        onReplaceAll = onReplaceAll,
        onClose = onCloseFindBar,
      )
      HorizontalDivider(thickness = 1.dp, color = palette.border)
    }

    val vScroll: ScrollState = rememberScrollState(initial = 0)
    val hScroll: ScrollState = rememberScrollState(initial = 0)
    var viewportHeightPx by remember { mutableIntStateOf(600) }
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    val effectiveFontSp = settings.effectiveFontSizeSp
    var previousFontSp by remember(tab.id) { mutableFloatStateOf(effectiveFontSp) }

    // Preserve viewed scroll region proportionally when zoom changes
    LaunchedEffect(effectiveFontSp) {
      val prev = previousFontSp
      if (prev > 0f && abs(effectiveFontSp - prev) > 0.05f) {
        val ratio = effectiveFontSp / prev
        val targetScroll = (vScroll.value * ratio).roundToInt().coerceAtLeast(0)
        vScroll.scrollTo(targetScroll)
        hScroll.scrollTo((hScroll.value * ratio).roundToInt().coerceAtLeast(0))
        previousFontSp = effectiveFontSp
      }
    }


    // Jump to target offset (Go To Line / Find / Project Search)
    LaunchedEffect(pendingScrollToOffset, textLayoutResult) {
      val target = pendingScrollToOffset ?: return@LaunchedEffect
      val layout = textLayoutResult ?: return@LaunchedEffect
      if (target.first == tab.id) {
        val safeOffset = target.second.coerceIn(0, tab.textFieldValue.text.length)
        val visualLine = layout.getLineForOffset(safeOffset)
        val topY = layout.getLineTop(visualLine).toInt()
        val scrollTarget = (topY - viewportHeightPx / 3).coerceAtLeast(0)
        vScroll.scrollTo(scrollTarget)
        if (!settings.wordWrap) {
          val xPos = layout.getHorizontalPosition(safeOffset, usePrimaryDirection = true).toInt()
          hScroll.scrollTo((xPos - 80).coerceAtLeast(0))
        }
        onConsumePendingScroll()
      }
    }

    val density = LocalDensity.current
    val codeTextStyle =
      TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = effectiveFontSp.sp,
        lineHeight = (effectiveFontSp * 1.45f).sp,
        color = palette.textPrimary,
      )
    val gutterFontSp = (effectiveFontSp - 1.5f).coerceAtLeast(7.5f)
    val gutterTextStyle =
      TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = gutterFontSp.sp,
        color = palette.textMuted,
      )
    val textMeasurer = rememberTextMeasurer(cacheSize = 128)

    val digitsCount = tab.totalLines.toString().length.coerceAtLeast(3)
    val gutterWidth = with(density) { (digitsCount * (gutterFontSp * 0.68f) + 14f).dp }

    val selectionColors =
      TextSelectionColors(
        handleColor = palette.accent,
        backgroundColor = palette.selectionBg,
      )

    // VisualTransformation ensuring exact offset mapping and safe fallback
    val highlightedAnnotated = tab.highlightedText
    val highlightedSourceText = tab.highlightedTextSource
    val visualTransformation =
      remember(highlightedAnnotated, highlightedSourceText) {
        VisualTransformation { input ->
          // Reference comparison is O(1); String equality here scanned the entire file on
          // every keystroke when the cursor was near the end of a long document.
          if (highlightedSourceText === input.text) {
            TransformedText(highlightedAnnotated, OffsetMapping.Identity)
          } else {
            TransformedText(input, OffsetMapping.Identity)
          }
        }
      }

    val latestZoomPercent by rememberUpdatedState(settings.zoomPercent)
    val latestBaseFontSp by rememberUpdatedState(settings.fontSizeSp)
    val latestOnPinchZoom by rememberUpdatedState(onPinchZoomChange)
    val latestOnPinchEnd by rememberUpdatedState(onPinchZoomEnd)

    // Pinch zoom PREVIEW: while the fingers move, the editor is only scaled on the GPU
    // (graphicsLayer). The real font size (which forces a full text relayout of the
    // whole document) is committed once, when the gesture ends.
    var pinchActive by remember { mutableStateOf(false) }
    var liveZoomPercent by remember { mutableIntStateOf(-1) }
    LaunchedEffect(settings.zoomPercent) {
      if (!pinchActive) liveZoomPercent = -1
    }

    BoxWithConstraints(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .clipToBounds()
          .onSizeChanged { viewportHeightPx = it.height }
          .pointerInput(tab.id) {
            // Intercept two-finger pinch on Initial pass so BasicTextField never enters text selection
            awaitEachGesture {
              awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
              var initialDistance: Float? = null
              var startZoom = latestZoomPercent
              var isPinching = false
              var targetZoom = startZoom

              do {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                val pressed = event.changes.filter { it.pressed }
                if (pressed.size >= 2) {
                  val p1 = pressed[0].position
                  val p2 = pressed[1].position
                  val dist = hypot(p1.x - p2.x, p1.y - p2.y)
                  if (!isPinching) {
                    isPinching = true
                    initialDistance = dist
                    startZoom = latestZoomPercent
                    targetZoom = startZoom
                    pinchActive = true
                    liveZoomPercent = startZoom
                  } else if (initialDistance != null && initialDistance > 16f) {
                    targetZoom =
                      (startZoom * (dist / initialDistance))
                        .roundToInt()
                        .coerceIn(EditorSettings.MIN_ZOOM_PERCENT, EditorSettings.MAX_ZOOM_PERCENT)
                    // Only a cheap layer-property update, no recomposition / relayout
                    liveZoomPercent = targetZoom
                  }
                  event.changes.forEach { it.consume() }
                } else if (isPinching) {
                  event.changes.forEach { it.consume() }
                }
              } while (pressed.isNotEmpty())

              if (isPinching) {
                pinchActive = false
                if (targetZoom != latestZoomPercent) {
                  // Single expensive relayout at the final size
                  latestOnPinchZoom(targetZoom, false)
                } else {
                  liveZoomPercent = -1
                }
                latestOnPinchEnd()
              }
            }
          }
    ) {
      val minEditorWidth = maxWidth - (if (settings.showLineNumbers) gutterWidth + 1.dp else 0.dp)
      val minEditorHeight = maxHeight

      Row(
        modifier =
          Modifier.fillMaxSize()
            .graphicsLayer {
              val live = liveZoomPercent
              val scale =
                if (live > 0) {
                  val base = latestBaseFontSp.toFloat()
                  val liveFont = (base * live / 100f).coerceIn(8f, 36f)
                  val currentFont = (base * latestZoomPercent / 100f).coerceIn(8f, 36f)
                  liveFont / currentFont
                } else 1f
              scaleX = scale
              scaleY = scale
              transformOrigin = TransformOrigin(0f, 0f)
            }
            .verticalScroll(vScroll)
      ) {
        // Line numbers gutter aligned pixel-for-pixel via TextLayoutResult
        if (settings.showLineNumbers) {
          val layoutHeightDp =
            textLayoutResult?.let { with(density) { it.size.height.toDp() } } ?: minEditorHeight
          val gutterHeight = maxOf(layoutHeightDp + 16.dp, minEditorHeight)

          Box(
            modifier =
              Modifier.width(gutterWidth)
                .height(gutterHeight)
                // Own render layer: the gutter repaints on every scroll frame, the code must not
                .graphicsLayer()
                .background(palette.gutterBg)
                .drawBehind {
                  val layout = textLayoutResult ?: return@drawBehind
                  val lineStartOffsets = tab.lineStartOffsets
                  if (lineStartOffsets.isEmpty()) return@drawBehind
                  val topPadPx = with(density) { 6.dp.toPx() }
                  val scrollTop = vScroll.value.toFloat()
                  val visibleBottom = scrollTop + viewportHeightPx.toFloat()
                  val activeCursorLine = tab.cursorLine

                  val firstVisibleVisualLine =
                    layout.getLineForVerticalPosition((scrollTop - topPadPx).coerceAtLeast(0f))
                  val firstVisibleCharOffset = layout.getLineStart(firstVisibleVisualLine)
                  val bs = lineStartOffsets.binarySearch(firstVisibleCharOffset)
                  val startLogicalLine =
                    (if (bs >= 0) bs else (-bs - 1) - 1).coerceIn(0, lineStartOffsets.lastIndex)

                  for (lineIdx in startLogicalLine until lineStartOffsets.size) {
                    val startOffset =
                      lineStartOffsets[lineIdx].coerceIn(0, layout.layoutInput.text.length)
                    val visualLine = layout.getLineForOffset(startOffset)
                    val yTop = layout.getLineTop(visualLine) + topPadPx
                    val yBottom = layout.getLineBottom(visualLine) + topPadPx
                    if (yTop > visibleBottom + 60f) break

                    val oneBasedLine = lineIdx + 1
                    val isCurrent = oneBasedLine == activeCursorLine
                    if (isCurrent) {
                      drawRect(
                        color = palette.currentLineBg,
                        topLeft = Offset(0f, yTop),
                        size = Size(size.width, yBottom - yTop),
                      )
                    }

                    val measured =
                      textMeasurer.measure(
                        text = oneBasedLine.toString(),
                        style =
                          gutterTextStyle.copy(
                            color = if (isCurrent) palette.textPrimary else palette.textMuted
                          ),
                      )
                    val xPos = size.width - measured.size.width - with(density) { 6.dp.toPx() }
                    val centeredY = yTop + ((yBottom - yTop) - measured.size.height) / 2f
                    drawText(
                      textLayoutResult = measured,
                      topLeft = Offset(xPos.coerceAtLeast(2f), centeredY),
                    )
                  }
                }
                .testTag("editor_line_gutter")
          )
          VerticalDivider(thickness = 1.dp, color = palette.border)
        }

        // Main Code Field
        val codeContainerModifier =
          if (settings.wordWrap) {
            Modifier.weight(1f).defaultMinSize(minHeight = minEditorHeight)
          } else {
            Modifier.weight(1f)
              .horizontalScroll(hScroll)
              .widthIn(min = minEditorWidth.coerceAtLeast(120.dp))
              .defaultMinSize(minHeight = minEditorHeight)
          }

        CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
          Box(
            modifier =
              codeContainerModifier
                .graphicsLayer()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .drawBehind {
                  val layout = textLayoutResult ?: return@drawBehind
                  val textLen = layout.layoutInput.text.length
                  if (textLen >= 0) {
                    // 1. Current line highlight
                    val safeCursor = tab.textFieldValue.selection.start.coerceIn(0, textLen)
                    val curVisualLine = layout.getLineForOffset(safeCursor)
                    val curTop = layout.getLineTop(curVisualLine)
                    val curBottom = layout.getLineBottom(curVisualLine)
                    drawRect(
                      color = palette.currentLineBg,
                      topLeft = Offset(-8f, curTop),
                      size = Size(size.width + 16f, curBottom - curTop),
                    )

                    // 2. Search matches highlight
                    for ((mIdx, match) in tab.searchMatches.withIndex()) {
                      if (match.start < textLen && match.end <= textLen && match.start < match.end) {
                        val vLine = layout.getLineForOffset(match.start)
                        val endLine = layout.getLineForOffset((match.end - 1).coerceAtLeast(match.start))
                        if (vLine == endLine) {
                          val x1 = layout.getHorizontalPosition(match.start, true)
                          val x2 = layout.getHorizontalPosition(match.end, true)
                          drawRect(
                            color =
                              if (mIdx == tab.activeSearchIndex) palette.syntax.searchActiveMatchBg
                              else palette.syntax.searchMatchBg,
                            topLeft = Offset(minOf(x1, x2), layout.getLineTop(vLine)),
                            size = Size(kotlin.math.abs(x2 - x1).coerceAtLeast(4f), layout.getLineBottom(vLine) - layout.getLineTop(vLine)),
                          )
                        }
                      }
                    }

                    // 3. Matching brackets highlight
                    tab.matchingBrackets?.let { (openIdx, closeIdx) ->
                      listOf(openIdx, closeIdx).forEach { pos ->
                        if (pos in 0 until textLen) {
                          val rect = layout.getBoundingBox(pos)
                          drawRect(
                            color = palette.syntax.bracketMatchBg,
                            topLeft = rect.topLeft,
                            size = rect.size,
                          )
                        }
                      }
                    }
                  }
                }
          ) {
            BasicTextField(
              value = tab.textFieldValue,
              onValueChange = onValueChange,
              enabled = true,
              readOnly = false,
              singleLine = false,
              textStyle = codeTextStyle,
              cursorBrush = SolidColor(palette.cursorColor),
              visualTransformation = visualTransformation,
              onTextLayout = { layout -> textLayoutResult = layout },
              keyboardOptions =
                KeyboardOptions(
                  capitalization = KeyboardCapitalization.None,
                  autoCorrectEnabled = false,
                  keyboardType = KeyboardType.Text,
                ),
              modifier =
                Modifier.fillMaxWidth()
                  .defaultMinSize(minHeight = minEditorHeight - 12.dp)
                  // Own render layer: cursor moves / highlight overlays don't re-record all lines
                  .graphicsLayer()
                  .testTag("code_editor_input"),
            )
          }
        }
      }

      // Transient Zoom indicator overlay badge
      androidx.compose.animation.AnimatedVisibility(
        visible = zoomBadgeVisible || pinchActive,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
      ) {
        val badgeShape = RoundedCornerShape(4.dp)
        Box(
          modifier =
            Modifier.clip(badgeShape)
              .background(palette.surfaceElevated.copy(alpha = 0.92f))
              .border(1.dp, palette.borderStrong, badgeShape)
              .padding(horizontal = 8.dp, vertical = 3.dp)
              .testTag("zoom_overlay_badge"),
        ) {
          Text(
            text = "${if (liveZoomPercent > 0) liveZoomPercent else settings.zoomPercent}%",
            color = palette.textPrimary,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
          )
        }
      }
    }

    // Autocomplete suggestion strip (docked cleanly above symbol bar)
    if (showCompletions && completionItems.isNotEmpty()) {
      AutocompleteStrip(
        items = completionItems,
        selectedIndex = selectedCompletionIndex,
        onSelectItem = onApplyCompletion,
        onMove = onMoveCompletion,
        onDismiss = onDismissCompletions,
      )
    }

    // Compact Programming Symbol Bar
    HorizontalDivider(thickness = 1.dp, color = palette.border)
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .height(32.dp)
          .background(palette.chromeBg)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 4.dp)
          .testTag("programming_symbol_bar"),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      PROGRAMMING_SYMBOLS.forEach { sym ->
        Box(
          modifier =
            Modifier.height(24.dp)
              .background(palette.surfaceElevated)
              .border(1.dp, palette.border)
              .clickable { onInsertSymbol(sym) }
              .padding(horizontal = if (sym == "Tab") 8.dp else 7.dp)
              .testTag("symbol_$sym"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = sym,
            color = palette.textPrimary,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
          )
        }
      }
    }
  }
}

@Composable
private fun AutocompleteStrip(
  items: List<CompletionItem>,
  selectedIndex: Int,
  onSelectItem: (CompletionItem) -> Unit,
  onMove: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val palette = AstraTheme.palette
  HorizontalDivider(thickness = 1.dp, color = palette.borderStrong)
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .background(palette.surfaceElevated)
        .testTag("autocomplete_panel")
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .height(24.dp)
          .background(palette.chromeBg)
          .padding(horizontal = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = "SUGESTOES (${items.size})",
        color = palette.textSecondary,
        fontFamily = InterFontFamily,
        fontSize = 10.sp,
        modifier = Modifier.weight(1f),
      )
      SmallBarButton("Ant", "ac_prev") { onMove(-1) }
      SmallBarButton("Prox", "ac_next") { onMove(1) }
      SmallBarButton("Inserir", "ac_insert") {
        items.getOrNull(selectedIndex)?.let(onSelectItem)
      }
      SmallBarButton("x", "ac_close", onDismiss)
    }

    Row(
      modifier =
        Modifier.fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 4.dp, vertical = 3.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      // Keep the suggestion strip lightweight; navigation buttons can still move through
      // the complete result set without composing hundreds of chips at once.
      items.take(12).forEachIndexed { index, item ->
        val selected = index == selectedIndex
        Row(
          modifier =
            Modifier.background(if (selected) palette.accentSubtle else palette.panelBg)
              .border(1.dp, if (selected) palette.accent else palette.border)
              .clickable { onSelectItem(item) }
              .padding(horizontal = 6.dp, vertical = 3.dp)
              .testTag("ac_item_${item.label}"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "[${item.kind.badge}]",
            color = palette.accent,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = item.label,
            color = palette.textPrimary,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = item.detail,
            color = palette.textMuted,
            fontFamily = InterFontFamily,
            fontSize = 9.sp,
          )
        }
      }
    }
  }
}

@Composable
private fun FindReplaceBar(
  findQuery: String,
  replaceQuery: String,
  showReplaceRow: Boolean,
  caseSensitive: Boolean,
  matchCount: Int,
  activeMatchIndex: Int,
  onFindQueryChange: (String) -> Unit,
  onReplaceQueryChange: (String) -> Unit,
  onToggleCase: () -> Unit,
  onFindPrev: () -> Unit,
  onFindNext: () -> Unit,
  onToggleReplaceRow: () -> Unit,
  onReplaceCurrent: () -> Unit,
  onReplaceAll: () -> Unit,
  onClose: () -> Unit,
) {
  val palette = AstraTheme.palette
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .background(palette.panelBg)
        .padding(horizontal = 6.dp, vertical = 4.dp)
        .testTag("find_replace_bar"),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      CompactInlineInput(
        value = findQuery,
        placeholder = "Localizar...",
        onValueChange = onFindQueryChange,
        modifier = Modifier.weight(1f).testTag("find_query_input"),
      )
      Text(
        text = if (matchCount == 0) "0/0" else "${activeMatchIndex + 1}/$matchCount",
        color = palette.textSecondary,
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 10.sp,
      )
      SmallBarButton(if (caseSensitive) "Aa*" else "Aa", "btn_find_case", onToggleCase)
      SmallBarButton("Ant", "btn_find_prev", onFindPrev)
      SmallBarButton("Prox", "btn_find_next", onFindNext)
      SmallBarButton("Subst", "btn_toggle_replace", onToggleReplaceRow)
      SmallBarButton("x", "btn_close_find", onClose)
    }

    if (showReplaceRow) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        CompactInlineInput(
          value = replaceQuery,
          placeholder = "Substituir por...",
          onValueChange = onReplaceQueryChange,
          modifier = Modifier.weight(1f).testTag("replace_query_input"),
        )
        SmallBarButton("Trocar", "btn_replace_one", onReplaceCurrent)
        SmallBarButton("Todas", "btn_replace_all", onReplaceAll)
      }
    }
  }
}

@Composable
private fun CompactInlineInput(
  value: String,
  placeholder: String,
  onValueChange: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = AstraTheme.palette
  Box(
    modifier =
      modifier
        .height(24.dp)
        .background(palette.editorBg)
        .border(1.dp, palette.border)
        .padding(horizontal = 6.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    if (value.isEmpty()) {
      Text(
        text = placeholder,
        color = palette.textMuted,
        fontFamily = InterFontFamily,
        fontSize = 11.sp,
      )
    }
    BasicTextField(
      value = value,
      onValueChange = onValueChange,
      singleLine = true,
      textStyle =
        TextStyle(
          fontFamily = JetBrainsMonoFontFamily,
          fontSize = 11.sp,
          color = palette.textPrimary,
        ),
      cursorBrush = SolidColor(palette.cursorColor),
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
private fun SmallBarButton(
  label: String,
  tag: String,
  onClick: () -> Unit,
) {
  val palette = AstraTheme.palette
  Box(
    modifier =
      Modifier.height(22.dp)
        .background(palette.surfaceElevated)
        .border(1.dp, palette.border)
        .clickable(onClick = onClick)
        .padding(horizontal = 6.dp)
        .testTag(tag),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      color = palette.textPrimary,
      fontFamily = InterFontFamily,
      fontSize = 10.sp,
    )
  }
}
