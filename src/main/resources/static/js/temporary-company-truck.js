document.addEventListener('DOMContentLoaded', function () {
    const $truck = $('#truck');
    const $measurement = $('#measurement');
    const $destination = $('#totalDestination');
    const $error = $('#measurement-error');
    let requestNumber = 0;

    function recalculate() {
        const selected = $measurement.find(':selected');
        const average = Number(selected.attr('data-average'));
        const distanceValue = $destination.find(':selected').attr('data-distance');
        $('#totalKm').val(distanceValue || '');
        if (!$measurement.val() || distanceValue == null || !Number.isFinite(average)) {
            $('#average, #litreQuantity, #totalOilsChange').val('');
            return;
        }
        const litres = Number(distanceValue) * average;
        const otherValue = Number($('#otherOils').val() || 0);
        const otherOils = Number.isFinite(otherValue) ? otherValue : 0;
        $('#average').val(average);
        $('#litreQuantity').val(litres.toFixed(2));
        $('#totalOilsChange').val((litres + otherOils).toFixed(2));
    }

    async function loadMeasurements(selectedId) {
        const currentRequest = ++requestNumber;
        const truckId = $truck.val();
        $measurement.empty().append(new Option('Select Measurement', '')).prop('disabled', true);
        $('#save-entry').prop('disabled', true);
        $error.prop('hidden', true);
        recalculate();
        if (!truckId) return;
        try {
            const response = await fetch('/averages/ajax/measurements/by-truck?truckId=' + encodeURIComponent(truckId));
            if (!response.ok) throw new Error('Unable to load measurements. Select the truck again to retry.');
            const items = await response.json();
            if (currentRequest !== requestNumber) return;
            items.forEach(function (item) {
                const option = new Option(item.text, item.id, false, String(item.id) === String(selectedId));
                option.setAttribute('data-average', item.average);
                $measurement.append(option);
            });
            if (items.length === 0) {
                $error.text('Configure a measurement average for this truck before saving.').prop('hidden', false);
            }
            $measurement.prop('disabled', false);
            $('#save-entry').prop('disabled', items.length === 0);
            recalculate();
        } catch (error) {
            if (currentRequest === requestNumber) {
                $error.text(error.message).prop('hidden', false);
            }
        }
    }

    $truck.on('change', function () { loadMeasurements(null); });
    $destination.on('change', recalculate);
    $measurement.on('change', recalculate);
    $('#otherOils').on('input', recalculate);
    loadMeasurements($measurement.attr('data-selected'));
});
