package com.keyboardtv.ime.lan

import android.content.Context
import android.net.ConnectivityManager
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.Collections

object NetworkAddress {

    /**
     * Returns a usable LAN IPv4 address. Prefers the active network
     * (Ethernet/Wi-Fi), then falls back to enumerating interfaces.
     */
    fun primaryIpv4(context: Context): String? {
        try {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            val network = manager?.activeNetwork
            val properties = network?.let { manager.getLinkProperties(it) }
            properties?.linkAddresses?.forEach { link ->
                val address = link.address
                if (isUsable(address)) return address.hostAddress
            }
        } catch (_: Exception) {
            // Fall through to interface enumeration.
        }

        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            Collections.list(interfaces).forEach { networkInterface ->
                if (!networkInterface.isUp || networkInterface.isLoopback) return@forEach
                Collections.list(networkInterface.inetAddresses).forEach { address ->
                    if (isUsable(address)) return address.hostAddress
                }
            }
        } catch (_: Exception) {
            return null
        }
        return null
    }

    private fun isUsable(address: InetAddress): Boolean {
        return address is Inet4Address &&
            !address.isLoopbackAddress &&
            !address.isLinkLocalAddress &&
            !address.isAnyLocalAddress
    }
}
