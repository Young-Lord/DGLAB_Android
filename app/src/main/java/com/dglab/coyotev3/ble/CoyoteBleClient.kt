package com.dglab.coyotev3.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanSettings
import android.bluetooth.le.ScanResult
import android.content.Context
import android.os.Build
import android.location.LocationManager

class CoyoteBleClient(context: Context) {
    private val appContext = context.applicationContext
    private val bluetoothManager: BluetoothManager =
        appContext.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter? = bluetoothManager.adapter
    private val scanner: BluetoothLeScanner?
        get() = adapter?.bluetoothLeScanner

    private var scanCallback: ScanCallback? = null
    private var bluetoothGatt: BluetoothGatt? = null

    fun isBluetoothEnabled(): Boolean = adapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun startScan(
        onDeviceFound: (BluetoothDevice, String?) -> Unit,
        onError: (String) -> Unit,
        onLog: (String) -> Unit
    ) {
        onLog("扫描预检: ${buildScanPrecheckReport()}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            onLog("提示: Android 12+ 通常不需要定位权限, 但部分机型仍要求系统定位开关开启")
        }
        if (!isBluetoothEnabled()) {
            onError("蓝牙未开启")
            return
        }
        if (scanCallback != null) {
            onLog("扫描请求被忽略: 已存在进行中的扫描")
            return
        }

        val seenAddresses = linkedSetOf<String>()
        var scanResultCount = 0
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device ?: return
                val advertisedName = result.scanRecord?.deviceName ?: device.name
                val hasTargetName = advertisedName?.startsWith(CoyoteBleConstants.NAME_PREFIX_MAIN) == true
                val hasTargetService = (
                    result.scanRecord
                        ?.serviceUuids
                        ?.any { parcelUuid -> parcelUuid.uuid == CoyoteBleConstants.SERVICE_V3_UUID }
                    ) == true
                val isCandidate = hasTargetName || hasTargetService

                scanResultCount += 1
                if (scanResultCount <= 12) {
                    onLog(
                        "广播[$scanResultCount]: name=${advertisedName ?: "<null>"} address=${device.address} rssi=${result.rssi} candidate=$isCandidate"
                    )
                }

                if (isCandidate) {
                    if (seenAddresses.add(device.address)) {
                        onLog("扫描命中设备: name=${advertisedName ?: "<null>"} address=${device.address}")
                    }
                    onDeviceFound(device, advertisedName)
                }
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                onLog("收到批量广播: count=${results.size}")
                results.forEach { result ->
                    onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, result)
                }
            }

            override fun onScanFailed(errorCode: Int) {
                onError("扫描失败: $errorCode")
            }
        }

        scanCallback = callback
        if (scanner == null) {
            onError("设备不支持 BLE 扫描")
            return
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
            .build()

        try {
            scanner?.startScan(emptyList(), settings, callback)
            onLog("已调用 BluetoothLeScanner.startScan(LOW_LATENCY, ALL_MATCHES)")
        } catch (securityException: SecurityException) {
            scanCallback = null
            onError("扫描启动失败(权限): ${securityException.message ?: "unknown"}")
        } catch (throwable: Throwable) {
            scanCallback = null
            onError("扫描启动异常: ${throwable.message ?: throwable::class.java.simpleName}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        val callback = scanCallback ?: return
        scanner?.stopScan(callback)
        scanCallback = null
    }

    fun buildScanPrecheckReport(): String {
        val sdk = Build.VERSION.SDK_INT
        val adapterPresent = adapter != null
        val scannerPresent = scanner != null
        val bluetoothEnabled = isBluetoothEnabled()
        val locationEnabled = isLocationEnabled()
        val supportsExtendedAdvertising = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            adapter?.isLeExtendedAdvertisingSupported == true
        } else {
            false
        }
        val supportsOffloadedFiltering = adapter?.isOffloadedFilteringSupported == true
        return "sdk=$sdk adapter=$adapterPresent scanner=$scannerPresent btEnabled=$bluetoothEnabled locationEnabled=$locationEnabled extAdv=$supportsExtendedAdvertising offloadFilter=$supportsOffloadedFiltering"
    }

    @SuppressLint("MissingPermission")
    fun connect(
        device: BluetoothDevice,
        onConnected: (String?) -> Unit,
        onDisconnected: () -> Unit,
        onError: (String) -> Unit,
        onNotifyData: (ByteArray) -> Unit,
        onBatteryData: (Int) -> Unit
    ) {
        if (!isBluetoothEnabled()) {
            onError("蓝牙未开启")
            return
        }
        stopScan()
        bluetoothGatt?.close()

        bluetoothGatt = device.connectGatt(appContext, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    val reason = if (status == 133) {
                        "连接失败 status=133，请断开后重试"
                    } else {
                        "连接失败 status=$status"
                    }
                    onError(reason)
                    gatt.close()
                    bluetoothGatt = null
                    return
                }

                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        gatt.discoverServices()
                    }

                    BluetoothProfile.STATE_DISCONNECTED -> {
                        onDisconnected()
                        gatt.close()
                        bluetoothGatt = null
                    }
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    onError("服务发现失败 status=$status")
                    return
                }

                val controlService = gatt.getService(CoyoteBleConstants.SERVICE_V3_UUID)
                if (controlService == null) {
                    onError("未找到 V3 服务")
                    return
                }

                val notifyCharacteristic =
                    controlService.getCharacteristic(CoyoteBleConstants.NOTIFY_CHARACTERISTIC_UUID)
                if (notifyCharacteristic != null) {
                    enableNotification(gatt, notifyCharacteristic)
                } else {
                    onError("未找到 150B 通知特性")
                }

                val batteryService = gatt.getService(CoyoteBleConstants.BATTERY_SERVICE_UUID)
                val batteryCharacteristic =
                    batteryService?.getCharacteristic(CoyoteBleConstants.BATTERY_CHARACTERISTIC_UUID)
                if (batteryCharacteristic != null) {
                    enableNotification(gatt, batteryCharacteristic)
                    gatt.readCharacteristic(batteryCharacteristic)
                } else {
                    onError("未找到 1500 电量特性")
                }

                onConnected(gatt.device.name)
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                when (characteristic.uuid) {
                    CoyoteBleConstants.NOTIFY_CHARACTERISTIC_UUID -> onNotifyData(value)
                    CoyoteBleConstants.BATTERY_CHARACTERISTIC_UUID -> {
                        onBatteryData(value.firstOrNull()?.toInt()?.and(0xFF) ?: -1)
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            @Suppress("DEPRECATION")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic
            ) {
                onCharacteristicChanged(gatt, characteristic, characteristic.value)
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    return
                }
                if (characteristic.uuid == CoyoteBleConstants.BATTERY_CHARACTERISTIC_UUID) {
                    onBatteryData(value.firstOrNull()?.toInt()?.and(0xFF) ?: -1)
                }
            }

            @Deprecated("Deprecated in Java")
            @Suppress("DEPRECATION")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                onCharacteristicRead(gatt, characteristic, characteristic.value, status)
            }
        }, if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) BluetoothDevice.TRANSPORT_LE else 0)
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        bluetoothGatt?.disconnect()
        bluetoothGatt?.close()
        bluetoothGatt = null
    }

    @SuppressLint("MissingPermission")
    fun write(data: ByteArray): Boolean {
        val gatt = bluetoothGatt ?: return false
        val service: BluetoothGattService = gatt.getService(CoyoteBleConstants.SERVICE_V3_UUID) ?: return false
        val characteristic = service.getCharacteristic(CoyoteBleConstants.WRITE_CHARACTERISTIC_UUID) ?: return false
        return writeCharacteristicCompat(gatt, characteristic, data)
    }

    @SuppressLint("MissingPermission")
    private fun enableNotification(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
        gatt.setCharacteristicNotification(characteristic, true)
        val cccd: BluetoothGattDescriptor =
            characteristic.getDescriptor(CoyoteBleConstants.CCCD_UUID) ?: return
        writeDescriptorCompat(gatt, cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
    }

    @SuppressLint("MissingPermission")
    private fun writeCharacteristicCompat(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        data: ByteArray
    ): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(
                characteristic,
                data,
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            ) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            run {
                characteristic.value = data
                gatt.writeCharacteristic(characteristic)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun writeDescriptorCompat(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        data: ByteArray
    ): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(descriptor, data) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            run {
                descriptor.value = data
                gatt.writeDescriptor(descriptor)
            }
        }
    }

    private fun isLocationEnabled(): Boolean {
        val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            locationManager.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

}
