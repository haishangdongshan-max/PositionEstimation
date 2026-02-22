package com.example.positionestimation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlin.math.*
import androidx.compose.ui.platform.LocalDensity

import androidx.compose.foundation.background
import com.example.positionestimation.ui.theme.Purple40
import com.example.positionestimation.ui.theme.PurpleGrey90
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.BorderStroke

import android.content.Context
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import android.content.ClipboardManager
import android.content.ClipData
import androidx.compose.foundation.clickable


// 1. 定义一个简单的边界数据类，用于缓存计算结果
data class MapBounds(
    val centerLon: Double,
    val centerLat: Double,
    val lonRange: Double,
    val latRange: Double
)


// Represents a single data point
data class DataPoint(
    val id: Int,
    var lonDegrees: String = "",
    var lonMinutes: String = "",
    var latDegrees: String = "",
    var latMinutes: String = "",
    var slantRange: String = ""
)

// Helper to convert Degrees/Minutes string to Decimal Degrees
fun dmsToDecimal(degreesStr: String, minutesStr: String): Double? {
    val degrees = degreesStr.toDoubleOrNull()
    val minutes = minutesStr.toDoubleOrNull()
    return if (degrees != null && minutes != null) {
        degrees + minutes / 60.0
    } else if (degrees != null && (minutesStr.isEmpty() || minutes == 0.0)) {
        degrees
    } else {
        null
    }
}

// Helper to convert Decimal Degrees to a DMS string
fun decimalToDms(decimal: Double): String {
    val degrees = floor(decimal).toInt()
    val minutes = (decimal - degrees) * 60.0
    return "%d° %.4f'".format(degrees, minutes)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            PositionEstimationApp()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PositionEstimationApp() {

    var tabIndex by remember { mutableStateOf(0) }
    val tabs = listOf("数据", "绘图")

    var dataPoints by remember { mutableStateOf(listOf(DataPoint(0), DataPoint(1), DataPoint(2))) }
    var nextDataPointId by remember { mutableStateOf(4) }
    var commonDepth by remember { mutableStateOf("") }

    // 控制菜单显示
    var showMenu by remember { mutableStateOf(false) }
    // 控制“关于”对话框显示
    var showAboutDialog by remember { mutableStateOf(false) }
    val estimatedPosition = remember(dataPoints, commonDepth) {
        if (dataPoints.count { dmsToDecimal(it.lonDegrees, it.lonMinutes) != null && dmsToDecimal(it.latDegrees, it.latMinutes) != null } >= 3) {
            calculateEstimatedPosition(dataPoints, commonDepth)
        } else {
            null
        }
    }

    // “关于”对话框组件
    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("关于") },
            text = { Text("位置估算 App\n版本 1.0.0\t2026-02-21\t©QiHongxi\n\n本程序通过多点测量斜距及水深(最少3个测量点，通过右下方的“+”可扩展至N个测量点)，利用最小二乘法估算目标的经纬度坐标，显示在最下方。") },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text("确定")
                }
            }
        )
    }								  

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("位置估算") },
                actions = {
														  
                    IconButton(onClick = { showMenu = true }) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "更多选项"
                        )
                    }

										   
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("关于") },
                            onClick = {
															   
                                showMenu = false
                                showAboutDialog = true // 开启对话框
                            }
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (tabIndex == 0) {
                FloatingActionButton(onClick = {
                    dataPoints = dataPoints + DataPoint(nextDataPointId++)
                }) {
                    Icon(Icons.Filled.Add, contentDescription = "添加数据点")
                }
            }
        },
        modifier = Modifier.systemBarsPadding()
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
//            TabRow(selectedTabIndex = tabIndex) {
//                tabs.forEachIndexed { index, title ->
//                    Tab(
//                        selected = tabIndex == index,
//                        onClick = { tabIndex = index },
//                        text = { Text(title) }
//                    )
//                }
//            }
            TabRow(
                selectedTabIndex = tabIndex,
                // 移除默认的底部蓝色指示线，因为我们要改变整个背景
                indicator = {},
                // 移除默认的分割线（可选）
                divider = {}
            ) {
                tabs.forEachIndexed { index, title ->
                    val isSelected = tabIndex == index
                    Tab(
                        selected = isSelected,
                        onClick = { tabIndex = index },
                        // 根据选中状态动态设置背景颜色
                        modifier = Modifier.background(
                            if (isSelected) Purple40 else Color.Transparent
                        ),
                        text = {
                            Text(
                                text = title,
                                // 根据选中状态动态设置文字颜色
                                color = if (isSelected) Color.White else Color.Gray,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    )
                }
            }
            when (tabIndex) {
                0 -> DataScreen(
                    dataPoints = dataPoints,
                    onDataPointChange = { index, newPoint ->
                        dataPoints = dataPoints.toMutableList().apply { this[index] = newPoint }
                    },
                    onDataPointDelete = { index ->
                        // 核心逻辑：移除对应索引的测量点
                        if (dataPoints.size > 1) { // 建议保留至少一个点，或者允许全删
                            dataPoints = dataPoints.toMutableList().apply { removeAt(index) }
                        }
                    },
                    estimatedPosition = estimatedPosition,
                    commonDepth = commonDepth,
                    onCommonDepthChange = { commonDepth = it }
                )
                1 -> MapScreen(dataPoints = dataPoints, estimatedPosition = estimatedPosition, commonDepthStr = commonDepth)
            }
        }
    }
}

@Composable
fun DataScreen(
    dataPoints: List<DataPoint>,
    onDataPointChange: (Int, DataPoint) -> Unit,
	onDataPointDelete: (Int) -> Unit, // 新增参数												 
    estimatedPosition: Pair<Double, Double>?,
    commonDepth: String,
    onCommonDepthChange: (String) -> Unit
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        // 【关键修改 1】将原来的全向 16.dp 改为仅垂直方向。
        // 这样移除了左右的默认留白，允许背景色占满整行。
        contentPadding = PaddingValues(vertical = 16.dp),
        // 暂时移除自动间距，改用手动 Padding 控制，以便更好地控制背景边界
        // verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 顶部的“水深”输入框
        item {
            // 【关键修改 2】普通项需要手动添加一个 Box 来设置左右 Padding，把它“挤”回去
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                OutlinedTextField(
                    value = commonDepth,
                    onValueChange = onCommonDepthChange,
                    label = { Text("水深 (m)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(fontSize = 18.sp)
                )
            }
        }

        itemsIndexed(dataPoints) { index, dataPoint ->
            // 确定需要高亮的索引（测量点1和3对应索引0和2）
            val isHighlighted = (index%2 == 0)

            // 【关键修改 3】列表项容器
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // 如果是高亮项，在这里应用背景色。
                    // 因为外部 LazyColumn 没有水平 padding，所以这个背景会从左到右撑满屏幕。
                    // 我们移除了圆角，让它变成真正的通栏背景样色。
                    //.then(if (isHighlighted) Modifier.background(Color.White) else Modifier)
                    // 无论是否有背景，内容都需要内部 padding，让输入框和文字保持对齐且不贴边。
                    // 增加了垂直 padding 让高亮区域看起来更明显。
                    .padding(horizontal = 16.dp, vertical = if (isHighlighted) 16.dp else 8.dp)
            ) {
                DataPointInput(
                    index = index,
                    dataPoint = dataPoint,
                    onValueChange = { onDataPointChange(index, it) },
					onDelete = { onDataPointDelete(index) } // 处理删除
                )
            }
        }

        if (estimatedPosition != null) {
//            item {
//                Card(
//                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
//                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F8E9)), // 极浅绿
//                    border = BorderStroke(1.dp, Color(0xFFC8E6C9))
//                ) {
//                    Column(modifier = Modifier.padding(16.dp)) {
//                        Text("估算位置 (纬度, 经度):", style = MaterialTheme.typography.labelLarge)
//                        Text(
//                            text = "${decimalToDms(estimatedPosition.first)}\n${decimalToDms(estimatedPosition.second)}",
//                            style = MaterialTheme.typography.headlineSmall,
//                            color = Color(0xFF2E7D32)
//                        )
//                    }
//                }
//            }
            item {
                Card(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth()
                        .clickable { // 添加点击事件
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val textToCopy = "估算位置: ${decimalToDms(estimatedPosition.first)}, ${decimalToDms(estimatedPosition.second)}"
                            val clip = ClipData.newPlainText("Estimated Position", textToCopy)
                            clipboard.setPrimaryClip(clip)

                            // 给用户一个反馈
                            Toast.makeText(context, "坐标已拷贝到剪贴板", Toast.LENGTH_SHORT).show()
                        },
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F8E9)),
                    border = BorderStroke(1.dp, Color(0xFFC8E6C9))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("估算位置 (点击拷贝):", style = MaterialTheme.typography.labelLarge, color = Color(0xFF2E7D32))
                        Text(
                            text = "${decimalToDms(estimatedPosition.first)}\n${decimalToDms(estimatedPosition.second)}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color(0xFF2E7D32)
                        )
                    }
                }
            }
        }
    }
}


@Composable
fun DataPointInput(
    index: Int,
    dataPoint: DataPoint,
    onValueChange: (DataPoint) -> Unit,
	onDelete: () -> Unit // 新增删除回调										  
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // 使用 Row 来水平排列标题和删除按钮
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("测量点 ${index + 1}", style = MaterialTheme.typography.titleLarge)
            
            // 删除按钮 "-"
            IconButton(onClick = onDelete) {
                Text(
                    text = "—", // 使用长破折号或减号
                    style = TextStyle(
                        color = Color.Red,
//                        fontSize = 24.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )
                )
            }
        }														  
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = dataPoint.lonDegrees,
                onValueChange = { onValueChange(dataPoint.copy(lonDegrees = it)) },
                label = { Text("经度 (°)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(fontSize = 18.sp)
            )
            OutlinedTextField(
                value = dataPoint.lonMinutes,
                onValueChange = { onValueChange(dataPoint.copy(lonMinutes = it)) },
                label = { Text("分 (')") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(fontSize = 18.sp)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = dataPoint.latDegrees,
                onValueChange = { onValueChange(dataPoint.copy(latDegrees = it)) },
                label = { Text("纬度 (°)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(fontSize = 18.sp)
            )
            OutlinedTextField(
                value = dataPoint.latMinutes,
                onValueChange = { onValueChange(dataPoint.copy(latMinutes = it)) },
                label = { Text("分 (')") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(fontSize = 18.sp)
            )
        }
        OutlinedTextField(
            value = dataPoint.slantRange,
            onValueChange = { onValueChange(dataPoint.copy(slantRange = it)) },
            label = { Text("斜距 (m)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
            textStyle = TextStyle(fontSize = 18.sp)
        )
    }
}

@Composable
fun MapScreen(dataPoints: List<DataPoint>, estimatedPosition: Pair<Double, Double>?, commonDepthStr: String) {
    val depth = commonDepthStr.toDoubleOrNull()
	// 2. 预过滤有效点：仅在 dataPoints 或 depth 变化时重新运行		 
    val validPoints = remember(dataPoints, depth) {
        dataPoints.mapNotNull { dp ->
            val lon = dmsToDecimal(dp.lonDegrees, dp.lonMinutes)
            val lat = dmsToDecimal(dp.latDegrees, dp.latMinutes)
            val slantRange = dp.slantRange.toDoubleOrNull()
            if (lon != null && lat != null && depth != null && slantRange != null && slantRange > depth) {
                val horizontalRange = sqrt(slantRange.pow(2) - depth.pow(2))
                Triple(lon, lat, horizontalRange)
            } else {
                null
            }
        }
    }

    // 3. 核心优化：预计算地图边界。
    // 将原本在 Canvas 内部的 minOf/maxOf 计算移出，避免每秒 60 次的重复计算
    val mapBounds = remember(validPoints, estimatedPosition) {
        val allPoints = validPoints.toMutableList()
        estimatedPosition?.let { (lat, lon) ->
            if (lat.isFinite() && lon.isFinite()) {
                allPoints.add(Triple(lon, lat, 0.0))
            }
        }

        if (allPoints.isEmpty()) return@remember null

        val minLon = allPoints.minOf { (lon, lat, range) -> lon - range / (111320.0 * cos(Math.toRadians(lat.coerceIn(-89.9, 89.9)))) }
        val maxLon = allPoints.maxOf { (lon, lat, range) -> lon + range / (111320.0 * cos(Math.toRadians(lat.coerceIn(-89.9, 89.9)))) }
        val minLat = allPoints.minOf { (lon, lat, range) -> lat - range / 111320.0 }
        val maxLat = allPoints.maxOf { (lon, lat, range) -> lat + range / 111320.0 }

        MapBounds(
            centerLon = (minLon + maxLon) / 2,
            centerLat = (minLat + maxLat) / 2,
            lonRange = (maxLon - minLon).coerceAtLeast(0.001),
            latRange = (maxLat - minLat).coerceAtLeast(0.001)
        )
    }
    var scale by remember { mutableStateOf(1f) }
    var offset_X by remember { mutableStateOf(0f) }
    var offset_Y by remember { mutableStateOf(0f) }
    val textMeasurer = rememberTextMeasurer()

    // 4. 资源预加载：避免在 Canvas 内部频繁创建 PathEffect 和画笔对象
    val density = LocalDensity.current
    val dashPathEffect = remember { PathEffect.dashPathEffect(floatArrayOf(30f, 20f), 0f) }
    //val stroke = remember { Stroke(width = 2.dp.toPx(), pathEffect = dashPathEffect) }
	val stroke = remember(density) {
        with(density) {
            Stroke(width = 2.dp.toPx(), pathEffect = dashPathEffect) 
        }
    }	 
    val pointRadius = with(density) { 5.dp.toPx() }
    val estPointRadius = with(density) { 8.dp.toPx() }
	// 数据变化时自动重置视角
    LaunchedEffect(validPoints, estimatedPosition) {
        scale = 1f
        offset_X = 0f
        offset_Y = 0f
    }

    if (validPoints.isEmpty() && estimatedPosition == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("无有效数据")
        }
        return
    }

//    Canvas(modifier = Modifier
//        .fillMaxSize()
//        .pointerInput(Unit) {
//            detectTransformGestures { _, pan, zoom, _ ->
//                scale = (scale * zoom).coerceIn(0.1f, 50f)
//                offset_X += pan.x
//                offset_Y += pan.y
//            }
//        }
    Canvas(modifier = Modifier
        .fillMaxSize()
        .pointerInput(Unit) {
            detectTransformGestures { centroid, pan, zoom, _ ->
                val oldScale = scale
                val newScale = (scale * zoom).coerceIn(0.1f, 50f)

                // 计算实际发生的缩放比例（考虑到被 coerceIn 限制后的情况）
                val actualZoom = newScale / oldScale

                // 核心公式：调整偏移量以保持触控点（centroid）下的地图位置不动
                // 偏移量应根据触控中心点进行补偿
                offset_X = (offset_X - centroid.x) * actualZoom + centroid.x + pan.x
                offset_Y = (offset_Y - centroid.y) * actualZoom + centroid.y + pan.y

                scale = newScale
            }
        }
    ) {
	
	    val bounds = mapBounds ?: return@Canvas
        
        // 5. 坐标转换参数预计算
        val initialScale = min(size.width / bounds.lonRange, size.height / bounds.latRange).toFloat() * 0.8f
        val currentTotalScale = initialScale * scale
		 

        // 定义内联转换函数以复用计算结果
        fun lonToX(lon: Double) = ((lon - bounds.centerLon).toFloat() * currentTotalScale + size.width / 2f + offset_X)
        fun latToY(lat: Double) = ((bounds.centerLat - lat).toFloat() * currentTotalScale + size.height / 2f + offset_Y)
																							 

        // 6. 绘图阶段：此处仅执行最基础的绘制命令

        validPoints.forEachIndexed  { index, (lon, lat, radiusMeters) ->

											
            val centerX = lonToX(lon)
            val centerY = latToY(lat)
            val radiusOnCanvas = (radiusMeters / 111320.0 * currentTotalScale).toFloat()
            
            // 绘制测量范围圆周
            drawCircle(
                color = Color.Blue,
                center = Offset(centerX, centerY),
                radius = radiusOnCanvas,
                style = stroke
            )
            // 绘制测量点中心
            drawCircle(
                color = Color.Red,
                center = Offset(centerX, centerY),
                radius = pointRadius
            )
            // 3. 【新增】绘制文字标签：测量点 N
            val label = "测量点 ${index + 1}"
            val textLayoutResult = textMeasurer.measure(
                text = label,
                style = TextStyle(
                    color = Color.Black,
                    fontSize = 12.sp,
                    background = Color.White.copy(alpha = 0.6f) // 给文字加个半透明底色，防止看不清
                )
            )

            // 将文字放在点的右上方
            drawText(
                textLayoutResult = textLayoutResult,
                topLeft = Offset(centerX + pointRadius + 4f, centerY - textLayoutResult.size.height.toFloat() - 4f)
            )
        }

        // 绘制估算位置点
        estimatedPosition?.let { (lat, lon) ->
            drawCircle(
                color = Color.Green,
                center = Offset(lonToX(lon), latToY(lat)),
                radius = estPointRadius
           )
       }
    }
} // MapScreen 结束
fun calculateEstimatedPosition(dataPoints: List<DataPoint>, commonDepthStr: String): Pair<Double, Double>? {
    val depth = commonDepthStr.toDoubleOrNull() ?: return null

    val decimalPoints = dataPoints.mapNotNull { dp ->
        val lon = dmsToDecimal(dp.lonDegrees, dp.lonMinutes)
        val lat = dmsToDecimal(dp.latDegrees, dp.latMinutes)
        val slantRange = dp.slantRange.toDoubleOrNull()
        if (lon != null && lat != null && slantRange != null && slantRange > depth) {
            val horizontalRange = sqrt(slantRange.pow(2) - depth.pow(2))
            mapOf("lon" to lon, "lat" to lat, "range" to horizontalRange)
        } else {
            null
        }
    }

    if (decimalPoints.size < 3) return null

    val avgLat = decimalPoints.map { it["lat"] as Double }.average()
    if (!avgLat.isFinite()) return null

    val cartesianPoints = decimalPoints.map {
        val lon = it["lon"] as Double
        val lat = it["lat"] as Double
        val range = it["range"] as Double
        val x = lon * 111320.0 * cos(Math.toRadians(avgLat))
        val y = lat * 111320.0
        Triple(x, y, range)
    }

    val n = cartesianPoints.size
    val a = Array(n - 1) { DoubleArray(2) }
    val b = DoubleArray(n - 1)

    val (x_0, y_0, r_0) = cartesianPoints[0]

    for (i in 1 until n) {
        val (x_i, y_i, r_i) = cartesianPoints[i]
        val index = i - 1
        a[index][0] = 2 * (x_i - x_0)
        a[index][1] = 2 * (y_i - y_0)
        b[index] = r_0.pow(2) - r_i.pow(2) + x_i.pow(2) - x_0.pow(2) + y_i.pow(2) - y_0.pow(2)
    }

    val at = transpose(a)
    val atA = multiply(at, a)
    val atAInv = invert(atA) ?: return null
    val atAInvAt = multiply(atAInv, at)
    val result = multiply(atAInvAt, b)

    val estimatedX = result[0]
    val estimatedY = result[1]

    if (!estimatedX.isFinite() || !estimatedY.isFinite()) return null

    val estimatedLat = estimatedY / 111320.0
    val estimatedLon = estimatedX / (111320.0 * cos(Math.toRadians(avgLat)))

    if (estimatedLat.isFinite() && estimatedLon.isFinite()) {
        return Pair(estimatedLat, estimatedLon)
    } else {
        return null
    }
}

// Matrix utility functions
fun transpose(matrix: Array<DoubleArray>): Array<DoubleArray> {
    val rows = matrix.size
    if (rows == 0) return emptyArray()
    val cols = matrix[0].size
    val result = Array(cols) { DoubleArray(rows) }
    for (i in 0 until rows) {
        for (j in 0 until cols) {
            result[j][i] = matrix[i][j]
        }
    }
    return result
}

fun multiply(a: Array<DoubleArray>, b: Array<DoubleArray>): Array<DoubleArray> {
    val aRows = a.size
    val aCols = a[0].size
    val bCols = b[0].size
    val result = Array(aRows) { DoubleArray(bCols) }
    for (i in 0 until aRows) {
        for (j in 0 until bCols) {
            for (k in 0 until aCols) {
                result[i][j] += a[i][k] * b[k][j]
            }
        }
    }
    return result
}

fun multiply(a: Array<DoubleArray>, b: DoubleArray): DoubleArray {
    val rows = a.size
    val cols = a[0].size
    val result = DoubleArray(rows)
    for (i in 0 until rows) {
        for (j in 0 until cols) {
            result[i] += a[i][j] * b[j]
        }
    }
    return result
}

fun invert(matrix: Array<DoubleArray>): Array<DoubleArray>? {
    if (matrix.size != 2 || matrix[0].size != 2) return null
    val (a, b) = matrix[0]
    val (c, d) = matrix[1]
    val determinant = a * d - b * c
    if (determinant == 0.0) return null
    val invDet = 1.0 / determinant
    return arrayOf(
        doubleArrayOf(d * invDet, -b * invDet),
        doubleArrayOf(-c * invDet, a * invDet)
    )
}