# Marine Benthic Botany & Zonation Rules (`Sea03_v15_living_ocean`)

Codified from marine benthic ecology principles for subtidal reefs, soft-sediment meadows, and current-swept drop-off walls:

1. **Substrate Separation (`sand` vs `rock`)**
   - **Seagrass / Eelgrass (`Zostera`, `s03_meadow.glb`)**: True marine angiosperms with creeping horizontal rhizomes. Must root strictly in **soft sediment/sand basins** (`sand >= rock`) with a bare-sand **grazing halo** separating the meadow from coral-bearing rock lips.
   - **Kelp (`Phaeophyceae`, `s03_kelp.glb`)**: Macroalgae lacking true roots; anchor strictly via **holdfasts onto hard rocky reefs** (`rock > sand + 0.15`), NEVER on loose bare sand.
2. **Stratified Canopy & Guild Clustering**
   - **Kelp Groves**: Cluster canopy + understory fronds on rocky shoulders with realistic **fucoxanthin olive-brown / golden-umber** pigment (never neon chartreuse), buried `0.085m` so holdfast margins stay seated into sloping rock.
   - **Staghorn Coral Guilds (`Acropora`, `s03_coral.glb`)**: Form **tiered multi-age colonies** (1 mother colony + 2 satellite colonies) on sunlit rock crests, aligned with local rock surface slope normal (`tops()` finite difference), never isolated lone twigs.
3. **Cross-Current Gorgonian Zonation (`Gorgonia`, `s03_fan_ledge.glb`)**
   - Sea fans inhabit **current-swept steep rock drop-off walls and deeper ledges**, oriented **perpendicular to prevailing shelf-to-abyss current** for filter-feeding efficiency, with depth red-light attenuation (**deep burgundy / plum-ochre**, never bright pink plastic or foreground bottom-frame clipping).
4. **Slope-Normal Grounding & Corridor Clearance**
   - All rock-attached flora tilt subtly with local rock normal and bury `0.06–0.085m`. Central swim lane (`x ∈ [-0.75, 0.75], z ∈ [-4.2, 1.8]`) remains completely unobstructed.
