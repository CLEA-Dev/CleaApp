package com.drcmind.cleaapp.data.remote

import android.content.Context
import android.security.NetworkSecurityPolicy
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Preuve sur appareil que la politique réseau de production est réellement
 * appliquée (#14) : le manifeste et `network_security_config.xml` interdisent
 * le trafic en clair, y compris vers le domaine de l'API.
 *
 * Les tests tournent en variante debug : celle-ci n'ouvre le cleartext que pour
 * la boucle locale (MockWebServer). Le domaine de production doit rester en
 * HTTPS dans les deux variantes.
 */
@RunWith(AndroidJUnit4::class)
class NetworkSecurityDeviceTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun cleartextInterditVersLeDomaineDeProduction() {
        val policy = NetworkSecurityPolicy.getInstance()

        assertFalse(
            "Le trafic vers le domaine de l'API doit être HTTPS uniquement",
            policy.isCleartextTrafficPermitted("clea.hercialabs.com")
        )
    }

    @Test
    fun laPolitiqueReseauEstBienEmbarquee() {
        val resourceId = context.resources.getIdentifier(
            "network_security_config",
            "xml",
            context.packageName
        )

        assertNotEquals(
            "Le manifeste doit pointer vers la network security config",
            0,
            resourceId
        )
    }

    @Test
    fun leDebugNOuvreQueLaBoucleLocale() {
        val policy = NetworkSecurityPolicy.getInstance()

        assertFalse(
            "Tout autre hôte reste interdit en clair",
            policy.isCleartextTrafficPermitted("example.com")
        )
    }
}
