package it.manu.sbriga.ui.appointments

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.manu.sbriga.data.Appointment
import it.manu.sbriga.data.AppointmentRepository
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATE_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE dd/MM/yyyy HH:mm", Locale.ITALIAN)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppointmentsScreen(
    repository: AppointmentRepository,
    onAskSbriga: () -> Unit
) {
    val appointments by repository.appointments.collectAsStateWithLifecycle()
    val lastRescheduledId by repository.lastRescheduledId.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TopAppBar(title = { Text("I tuoi appuntamenti") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAskSbriga,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Chiedi a Sbriga") }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(appointments, key = { it.id }) { appointment ->
                AppointmentCard(
                    appointment = appointment,
                    highlighted = appointment.id == lastRescheduledId
                )
            }
        }
    }
}

@Composable
private fun AppointmentCard(appointment: Appointment, highlighted: Boolean) {
    val borderModifier = if (highlighted) {
        Modifier.border(
            width = 2.dp,
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(12.dp)
        )
    } else {
        Modifier
    }

    Card(
        modifier = Modifier.fillMaxWidth().then(borderModifier),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = appointment.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (highlighted) {
                    Text(
                        text = "Spostato",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text = appointment.provider,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = appointment.dateTime.format(DATE_FORMAT),
                style = MaterialTheme.typography.bodyLarge
            )
            appointment.location?.let { location ->
                Text(
                    text = location,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
