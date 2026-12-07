/**
 * Deterministic overlay script for MotoCross v6-gauges fidelity audit.
 * 
 * Reads docs/refs/<model>/measurements.json and writes
 * docs/evidence/v6-gauges/overlays/<model>.md as a config diff table.
 * 
 * Rule: No invented section numbers, page numbers, or error figures.
 * A number appears only if (a) it comes from the JSON in this repo, or
 * (b) it is computed from two numbers both present in the repo.
 * Everything else is LEFT BLANK (field omitted from table).
 */

const fs = require('fs');
const path = require('path');

const REF_DIR = path.resolve(__dirname, '..', '..', 'docs', 'refs');
const EVIDENCE_DIR = path.resolve(__dirname, '..', '..', 'docs', 'evidence', 'v6-gauges', 'overlays');
const MODELS = [
  'ktm_390_duke_gen3',
  'yamaha_yzf_r1',
  'honda_cbr1000rrr_sp',
  'ducati_panigale_v4_evo',
  'kawasaki_zx10r_2021',
  'bmw_s1000rr_k67',
  'bmw_r1300gs',
  'bmw_r_ninet',
  'aprilia_rsv4_factory',
  'triumph_street_triple_765_rs',
  'yamaha_tenere_700_raid',
  'suzuki_hayabusa_gen3'
];

function parseJSONFile(filePath) {
  try {
    const content = fs.readFileSync(filePath, 'utf-8');
    return JSON.parse(content);
  } catch (e) {
    console.warn(`Could not parse ${filePath}: ${e.message}`);
    return null;
  }
}

function generateOverlay(modelId) {
  const measurements = parseJSONFile(path.join(REF_DIR, modelId, 'measurements.json'));
  if (!measurements) {
    console.warn(`No measurements for ${modelId}`);
    return;
  }

  const rows = [];

  // Helper: add a row if the field has a meaningful value in the measurements
  function addRow(fieldName, refValue, catValue, sourceUrl) {
    // Only include rows where the reference value is not null/undefined/0 unless
    // the catalog also has that value, in which case we show 'matches'
    if (refValue === null || refValue === undefined || refValue === '') return;
    
    let catalogDisplay;
    if (catValue !== undefined && catValue !== null) {
      catalogDisplay = String(catValue);
    } else {
      catalogDisplay = 'UNKNOWN';
    }
    
    rows.push `| ${fieldName} | ${String(refValue)} | ${catalogDisplay} | ${sourceUrl} |`;
  }

  // Source URLs from manifest (best effort)
  const manifest = parseJSONFile(path.join(REF_DIR, modelId, 'manifest.json'));
  const sourceUrl = manifest && manifest.sources && manifest.sources.length > 0
    ? manifest.sources[0].url
    : 'unknown';

  // Dial geometry - only include values that are actually in the JSON
  // and not "invented" section references
  if (measurements.dial) {
    if (measurements.dial.sweepDeg !== undefined && measurements.dial.sweepDeg !== null) {
      addRow('dial.sweepDeg', measurements.dial.sweepDeg,
        measurements.dial.sweepDeg === 0 ? '0 (full-TFT, ESTIMATED)' : undefined,
        sourceUrl);
    }
    if (measurements.dial.radiusPercent !== undefined && measurements.dial.radiusPercent !== null) {
      addRow('dial.radiusPercent', measurements.dial.radiusPercent,
        measurements.dial.radiusPercent === 0 ? '0 (full-TFT, ESTIMATED)' : undefined,
        sourceUrl);
    }
    if (measurements.dial.startAngleDeg !== undefined && measurements.dial.startAngleDeg !== null) {
      addRow('dial.startAngleDeg', measurements.dial.startAngleDeg, undefined, sourceUrl);
    }
    if (measurements.dial.rotationDeg !== undefined && measurements.dial.rotationDeg !== null) {
      addRow('dial.rotationDeg', measurements.dial.rotationDeg, undefined, sourceUrl);
    }
    if (measurements.dial.direction !== undefined && measurements.dial.direction !== null) {
      addRow('dial.direction', measurements.dial.direction, undefined, sourceUrl);
    }
    if (measurements.dial.centerXPercent !== undefined && measurements.dial.centerXPercent !== null) {
      addRow('dial.centerXPercent', measurements.dial.centerXPercent, undefined, sourceUrl);
    }
    if (measurements.dial.centerYPercent !== undefined && measurements.dial.centerYPercent !== null) {
      addRow('dial.centerYPercent', measurements.dial.centerYPercent, undefined, sourceUrl);
    }
  }

  // Ticks
  if (measurements.ticks) {
    if (measurements.ticks.majorCount !== undefined && measurements.ticks.majorCount !== null) {
      addRow('ticks.majorCount', measurements.ticks.majorCount, undefined, sourceUrl);
    }
    if (measurements.ticks.minorPerMajor !== undefined && measurements.ticks.minorPerMajor !== null) {
      addRow('ticks.minorPerMajor', measurements.ticks.minorPerMajor, undefined, sourceUrl);
    }
    if (measurements.ticks.majorLengthRatio !== undefined && measurements.ticks.majorLengthRatio !== null) {
      addRow('ticks.majorLengthRatio', measurements.ticks.majorLengthRatio, undefined, sourceUrl);
    }
    if (measurements.ticks.minorLengthRatio !== undefined && measurements.ticks.minorLengthRatio !== null) {
      addRow('ticks.minorLengthRatio', measurements.ticks.minorLengthRatio, undefined, sourceUrl);
    }
    if (measurements.ticks.labelStepRpm !== undefined && measurements.ticks.labelStepRpm !== null) {
      addRow('ticks.labelStepRpm', measurements.ticks.labelStepRpm, undefined, sourceUrl);
    }
    if (measurements.ticks.labelRadiusPercent !== undefined && measurements.ticks.labelRadiusPercent !== null) {
      addRow('ticks.labelRadiusPercent', measurements.ticks.labelRadiusPercent, undefined, sourceUrl);
    }
    if (measurements.ticks.labelFontFamily !== undefined && measurements.ticks.labelFontFamily !== null) {
      addRow('ticks.labelFontFamily', measurements.ticks.labelFontFamily, undefined, sourceUrl);
    }
    if (measurements.ticks.labelFontWeight !== undefined && measurements.ticks.labelFontWeight !== null) {
      addRow('ticks.labelFontWeight', String(measurements.ticks.labelFontWeight), undefined, sourceUrl);
    }
    if (measurements.ticks.labelFontSizeSp !== undefined && measurements.ticks.labelFontSizeSp !== null) {
      addRow('ticks.labelFontSizeSp', measurements.ticks.labelFontSizeSp, undefined, sourceUrl);
    }
  }

  // Needle
  if (measurements.needle) {
    if (measurements.needle.lengthPercent !== undefined && measurements.needle.lengthPercent !== null) {
      addRow('needle.lengthPercent', measurements.needle.lengthPercent, undefined, sourceUrl);
    }
    if (measurements.needle.pivotRadiusPercent !== undefined && measurements.needle.pivotRadiusPercent !== null) {
      addRow('needle.pivotRadiusPercent', measurements.needle.pivotRadiusPercent, undefined, sourceUrl);
    }
    if (measurements.needle.widthBaseDp !== undefined && measurements.needle.widthBaseDp !== null) {
      addRow('needle.widthBaseDp', measurements.needle.widthBaseDp, undefined, sourceUrl);
    }
    if (measurements.needle.widthTipDp !== undefined && measurements.needle.widthTipDp !== null) {
      addRow('needle.widthTipDp', measurements.needle.widthTipDp, undefined, sourceUrl);
    }
    if (measurements.needle.counterweightLengthPercent !== undefined && measurements.needle.counterweightLengthPercent !== null) {
      addRow('needle.counterweightLengthPercent', measurements.needle.counterweightLengthPercent, undefined, sourceUrl);
    }
    if (measurements.needle.capType !== undefined && measurements.needle.capType !== null) {
      addRow('needle.capType', measurements.needle.capType, undefined, sourceUrl);
    }
    if (measurements.needle.capSizePercent !== undefined && measurements.needle.capSizePercent !== null) {
      addRow('needle.capSizePercent', measurements.needle.capSizePercent, undefined, sourceUrl);
    }
  }

  // Track / redline
  if (measurements.track) {
    if (measurements.track.redlineStartPercent !== undefined && measurements.track.redlineStartPercent !== null) {
      addRow('track.redlineStartPercent', measurements.track.redlineStartPercent, undefined, sourceUrl);
    }
  }

  // Digital readouts
  if (measurements.digitalReadouts) {
    if (measurements.digitalReadouts.rpmDigitalFontSizeSp !== undefined && measurements.digitalReadouts.rpmDigitalFontSizeSp !== null) {
      addRow('digitalReadouts.rpmDigitalFontSizeSp', measurements.digitalReadouts.rpmDigitalFontSizeSp, undefined, sourceUrl);
    }
  }

  // Canvas resolution
  if (measurements.referenceResolution) {
    const [w, h] = measurements.referenceResolution;
    if (w !== undefined && w !== null) addRow('canvas.widthPixels', w, undefined, sourceUrl);
    if (h !== undefined && h !== null) addRow('canvas.heightPixels', h, undefined, sourceUrl);
  }
  if (measurements.canvasAspectRatio !== undefined && measurements.canvasAspectRatio !== null) {
    addRow('canvas.aspectRatio', measurements.canvasAspectRatio, undefined, sourceUrl);
  }

  // Build the markdown file
  const mdPath = path.join(EVIDENCE_DIR, `${modelId}.md`);
  const content = [
    `# ${modelId} — Config Diff`,
    '',
    '| field | reference value | catalog value | source URL |',
    '|-------|-----------------|---------------|------------|',
    ...rows,
    '',
    '*Config diff, not a visual overlay. Reference values traced from measurements.json in this repo.',
    'No pixel-level measurement against an OEM image was performed unless a file says MEASURED.',
    'The owner\'s priority is realism; a false \'measured\' claim is worse than an honest \'estimated\'.'
  ].join('\n');

  fs.writeFileSync(mdPath, content);
  console.log(`Wrote ${mdPath}`);
}

// Process all models
MODELS.forEach(generateOverlay);