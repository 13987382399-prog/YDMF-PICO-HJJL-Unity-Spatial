"""Bind in model space. +X is the nose, +Y dorsal, +Z port."""
import numpy as np

PARENTS = (-1, 0, 0, 2, 3, 4, 5, 6, 0, 8, 0, 10)
# The stock tail curls down and to port. Keep the hinges inside the peduncle.
REST = np.array([
    [.08,0,0], [.24,0,0], [-.04,.023,0], [-.15,.032,0],
    [-.25,.042,0], [-.325,.044,-.016], [-.377,.038,-.024], [-.422,.022,-.019],
    [.263,-.067,.127], [.265,-.118,.273],
    [.251,-.067,-.127], [.217,-.118,-.273]
], dtype=np.float64)


def ramp(value, low, high):
    if high <= low:
        raise ValueError("Use an increasing interval and negate the coordinate for reverse travel")
    t = np.clip((value-low)/(high-low), 0., 1.)
    return t*t*(3.-2.*t)


def build_skin_weights(pos):
    x,y,z = pos.T
    span = abs(z)
    # Progress increases towards the tail. Keep the fan rigid across its span.
    aft = -x + .045*ramp(span, .045, .17)*ramp(-x, .30, .41)
    weights = np.zeros((len(x),12), dtype=np.float64)
    chain = (1,0,2,3,4,5,6,7)
    remaining = np.ones_like(x)
    for prev, bone, width in zip(chain,chain[1:],(.12,.109,.096,.076,.060,.045,.043)):
        centre = -REST[1 if bone==0 else bone,0]
        influence = ramp(aft, centre-width, centre+width)
        weights[:,prev] = remaining-influence
        remaining = influence
    weights[:,7] = remaining

    # Blend only the flippers, never the jaw, into the two pectoral chains.
    fin = ramp(span,.114,.18)*ramp(-y,.032,.086)*ramp(x,.0,.07)
    tip = ramp(span,.21,.34)
    weights[:,:8] *= 1-fin[:,None]
    for side, upper in ((1,8),(-1,10)):
        mask = fin*(side*z>0)
        weights[:,upper] = mask*(1-tip)
        weights[:,upper+1] = mask*tip
    assert weights.min() >= -1e-7
    assert not np.any(weights[x>-.30,7])
    ids = np.argsort(-weights,axis=1)[:,:4]
    w = np.take_along_axis(weights,ids,axis=1)
    w /= w.sum(axis=1, keepdims=True)
    ids[w==0] = 0
    return ids.astype(np.uint8),w.astype(np.float32)
