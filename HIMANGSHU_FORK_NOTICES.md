# RajTune fork notices

RajTune is a public fork derived from [EchoMusicApp/Echo-Music](https://github.com/EchoMusicApp/Echo-Music), distributed under the GNU GPL version 3; see [`LICENSE`](LICENSE). Required upstream source notices and attribution are retained. This fork is not affiliated with or endorsed by the upstream author.

Fork changes include the RajTune product name across app-facing copy, developer credit for Himangshu Raj Gogoi, the optional UPI support entry, removal of upstream-only promotional/community links, and routing update checks to this fork's releases. The app id and legacy integration identifiers remain unchanged for compatibility.

The source contains upstream code and dependencies; this project does not claim sole authorship.

## SimpMusic feature-spec adaptations

Some features are reimplemented from the SimpMusic v2.8.0-v2.9.0 feature specifications by maxrave-dev: Based on SimpMusic by maxrave-dev. SimpMusic is GPL-3.0 and RajTune is GPL-3.0 (see LICENSE), so these adaptations stay under GPL-3.0 with attribution retained in the adapted files. The current port reimplements the specifications and does not copy SimpMusic source verbatim; if upstream code is copied directly in future, its original copyright notices must be retained in those files. Showing this attribution on the in-app About/Credits screen is a follow-up.

The app-wide artwork glow (artwork-palette animated background that pulses with the song bass) and the inline clear-to-tinted liquid-glass slider in Settings > Appearance > Liquid Glass were likewise adapted from the extracted SimpMusic behaviour (animated artwork background / pulse-to-beat and clear-to-tinted glass controls), reimplemented on RajTune's existing artwork washes, playback-session visualizer and glass surface-opacity setting. Based on SimpMusic by maxrave-dev (GPL-3.0).
