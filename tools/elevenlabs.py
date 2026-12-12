"""Makes the sounds of the creatures with ElevenLabs sound effects (https://elevenlabs.io), an AI for sound.

Run from the repository root:
    python3 tools/elevenlabs.py [creature ...]   # every creature when none is named

A clip already in tools/elevenlabs/ is not asked for again (delete it to get another take), so running the script
again only costs the missing clips. Each clip is then cleaned (silence trimmed, low rumble and hiss filtered,
loudness evened out), turned into a mono OGG (Minecraft only places mono sounds in the world) in
assets/abysse/sounds/entity/<creature>/<kind>.ogg, and its event in sounds.json points to it. A preview of each
creature (its five sounds one after the other) is written to the folder given in ABYSSE_PREVIEW, if set.

The API key is never in this file: the network of the build machine adds it to the request
(or set ELEVENLABS_API_KEY to send it yourself). Clips of the free plan must credit ElevenLabs (see README).
"""
import json
import os
import subprocess
import sys
import urllib.request

API = 'https://api.elevenlabs.io/v1/sound-generation'
ASSETS = 'src/main/resources/assets/abysse'
RAW = 'tools/elevenlabs'
KINDS = ('ambient', 'hurt', 'death', 'attack', 'special')
LENGTH = {'ambient': 2.0, 'hurt': 0.8, 'death': 2.0, 'attack': 1.0, 'special': 1.8}
# Loudness per kind (LUFS): calls stay in the background, attacks and specials come forward.
LOUDNESS = {'ambient': -18, 'hurt': -15, 'death': -16, 'attack': -14, 'special': -14}
# Said to every prompt: the user found the first, shrill try painful and the next ones too deep.
STYLE = 'creature sound effect for a game, mid-pitched, not shrill, clean, no music'
STYLE_ATTACK = 'creature attack sound effect for a game, sharp and punchy, can be high-pitched but not piercing, ' \
               'clean, no music'


def c(ambient, hurt, death, attack, special, /, **lengths):
    """The five sounds of a creature: prompts, and lengths that differ from LENGTH."""
    return {'ambient': ambient, 'hurt': hurt, 'death': death, 'attack': attack, 'special': special,
            'lengths': lengths}


CREATURES = {
    # Layer 1
    'hammerbeak': c(
        'call of a large cliff bird with a hard heavy beak, a clear medium croaking caw echoing off rock walls',
        'short pained squawk of a large bird',
        'large bird crying out and falling silent, a fading croak',
        'sharp high screech of a diving bird of prey with a hard beak cracking like a hammer on stone',
        'large bird diving fast, wind rushing over feathers, rising screech'),
    'silkfang': c(
        'soft chittering clicks of a big spider, mandibles clicking',
        'short hissing squeal of a big spider',
        'big spider curling up, legs scraping, dying hiss',
        'quick sharp hiss and mandible snap of a spider biting',
        'wet spitting sound of a spider shooting a strand of sticky silk',
        special=1.2),
    'silkfang_matriarch': c(
        'deep rattling chitter of a huge spider queen, clicking mandibles',
        'angry hissing shriek of a huge spider',
        'huge spider collapsing, long dying hiss and legs scraping on rock',
        'heavy mandibles snapping shut with a sharp hiss',
        'roaring hiss of a giant spider queen, chittering rising to a screech', special=2.2),
    # Layer 2
    'corpse_weeper': c(
        'eerie long-necked bird softly weeping, a sobbing coo like a crying person, echo in a forest',
        'short pained bird cry',
        'bird giving a last sob and falling silent',
        'bird striking with its beak, a short sharp cry and flapping wings',
        'a bird mimicking a faint human voice, murmured indistinct words, eerie and hollow, no clear speech'),
    'weeper_alpha': c(
        'huge bird weeping with several overlapping sobbing voices, eerie and mournful, forest echo',
        'pained wailing of a huge bird',
        'huge bird letting out a long fading wail and crashing down',
        'heavy wingbeat and a sharp cry of a big bird swooping',
        'chorus of many weeping bird voices rising together, haunting and dark, no clear words', special=3.0),
    'inbyo': c(
        'heavy ape grunting and huffing, medium deep',
        'short angry grunt of a big ape in pain',
        'big ape groaning and slumping down heavily',
        'big ape roaring as it charges, feet pounding',
        'big ape drumming its chest with both fists, hollow thumping beats', special=2.5),
    # Layer 3
    'madokajack': c(
        'distant screech of a vast bird of prey echoing across a huge chasm',
        'pained screech of a giant raptor',
        'giant raptor crying and falling, wings flapping weakly',
        'talons striking and a sharp high raptor cry',
        'giant wings beating as a raptor swoops down, wind rushing, rising cry'),
    'neritantan': c(
        'small furry rodent squeaking softly',
        'small rodent squeal of pain',
        'small rodent tiny last squeak',
        'small rodent nibbling and chattering its teeth',
        'small rodent shrieking a high alarm call, repeated quick squeaks', hurt=0.6, attack=0.8),
    'amakagame': c(
        'plant creature quietly chewing, wet leafy crunching',
        'plant creature rustling violently, a wet squelch',
        'large plant wilting with a long creak and rustle of leaves',
        'big plant maw biting, wet crunch',
        'large plant jaws snapping shut, loud woody snap and leaves rustling', special=1.0),
    'crimson_splitjaw': c(
        'large serpent rumbling and hissing low, scales scraping on rock',
        'serpent hissing in pain',
        'giant serpent letting out a long hiss and collapsing heavily',
        'four jaws snapping shut, sharp hiss of a serpent biting',
        'rock cracking and grinding as a giant serpent burrows through stone', special=2.2),
    # Layer 4
    'shroombear': c(
        'big bear rumbling and sniffing, mushroom caps rustling on its back',
        'bear growling in pain',
        'big bear groaning and falling heavily',
        'bear roaring and swiping with its claws',
        'big bear curling up with a groan, soft puff of spores'),
    'amaranthine_deceptor': c(
        'swarm of tiny insects rustling in flowers, soft buzzing',
        'swarm of insects buzzing angrily',
        'swarm of insects dispersing, buzzing fading away',
        'swarm of tiny insects feeding, wet clicking and buzzing',
        'swarm of insects pouncing all at once, sudden loud buzzing whoosh'),
    'kazura_squid': c(
        'squid creature gurgling wetly, bubbling',
        'squid squealing and splashing',
        'squid creature collapsing with a wet slap and a last gurgle',
        'slimy tentacle lashing with a wet whip crack',
        'squid squirting a burst of ink, wet splash', special=1.2),
    'orb_piercer': c(
        'armoured creature clicking its plates, chitinous clicks',
        'armour plates rattling, pained screech',
        'armoured shell cracking and falling with a heavy clatter',
        'volley of sharp spines shooting out, quick whooshes',
        'spines bristling and rattling as an armoured creature tenses up'),
    # Layer 5
    'gravefin': c(
        'large eel swimming, soft water swirl and bubbles',
        'eel thrashing in water, pained hiss',
        'large fish flopping weakly and going still',
        'eel jaws snapping with a splash',
        'large eel leaping out of the water with a big splash'),
    'glimmerbell': c(
        'soft glassy chime of a drifting jellyfish, gentle and luminous',
        'cracked glassy chime',
        'glassy chimes fading out slowly, shimmering',
        'clear bright chime ringing once',
        'enchanting soft melody of glass chimes calling, hypnotic', special=2.5),
    'tidebound_sentinel': c(
        'huge crab-like construct rumbling, shell plates grinding, water dripping',
        'heavy shell cracking, low groan',
        'huge shelled construct collapsing with a crash of stone and water',
        'heavy claw striking stone, loud crack',
        'giant crab rearing up, shell grinding, deep rumble and splash'),
    # Layer 6
    'stray_narehate': c(
        'distorted creature muttering in a low broken voice, unintelligible gibberish, no clear words',
        'distorted creature groaning in pain',
        'distorted creature giving a long broken sigh and falling',
        'distorted creature striking with a grunt',
        'distorted creature shrieking, raw and broken, not piercing'),
    'prismscale': c(
        'crystals gently tinkling as a lizard moves',
        'crystals cracking, lizard hissing',
        'crystals shattering into pieces',
        'lizard snapping its jaws, crystals clinking',
        'crystals ringing loudly, resonant glassy ringing'),
    'turbinid_dragon': c(
        'large dragon growling low with a resonant shell echo',
        'dragon roaring in pain',
        'large dragon giving a long dying roar and crashing down',
        'dragon blasting a burst of wind with a roar',
        'giant spiral shell spinning faster and faster, howling wind vortex', special=3.0),
    # Layer 7
    'still_watcher': c(
        'tall wooden-like figure creaking slowly, eerie quiet',
        'wood creaking and cracking sharply',
        'tall figure collapsing, wood cracking and clattering',
        'fast heavy strike, sharp crack',
        'creaking neck turning slowly, eerie low groan'),
    'hollow_hound': c(
        'blind hound panting heavily, soft whine',
        'hound yelping in pain',
        'hound whimpering and falling silent',
        'hound snarling and biting',
        'hound sniffing the air and ears flapping, a low curious growl'),
    'mirage_weaver': c(
        'faint eerie whispers with shimmering cloth rustling, no clear words',
        'shimmering cloth tearing, short gasp',
        'whispers fading into silence with fluttering cloth',
        'crystal shard thrown, glassy whoosh',
        'shimmering magical weaving sound, rippling and echoing', special=2.0),
    'abyss_node': c(
        'crystal node humming softly with a dark resonance',
        'crystal cracking with an electric crackle',
        'crystal node shattering with a deep ringing burst',
        'crystal shard fired with a glassy zap',
        'crystal node pulsing with a deep throbbing hum'),
    'abyss_heart': c(
        'huge organic heart beating slowly, deep wet thumps',
        'giant heart flesh tearing, deep groan',
        'giant heartbeat slowing and stopping, then silence',
        'dark crystal shard fired with a deep whoosh',
        'giant heart pounding hard and fast, deep booming beats', ambient=1.5, special=2.5),
}


def generate(text, seconds, path):
    body = json.dumps({'text': text, 'duration_seconds': seconds, 'prompt_influence': 0.6}).encode()
    req = urllib.request.Request(API, data=body, method='POST',
                                 headers={'Content-Type': 'application/json', 'User-Agent': 'abysse-tools'})
    key = os.environ.get('ELEVENLABS_API_KEY')
    if key:
        req.add_header('xi-api-key', key)
    with urllib.request.urlopen(req, timeout=180) as res:
        data = res.read()
        cost = res.headers.get('Character-Cost')
    with open(path, 'wb') as f:
        f.write(data)
    return cost


def clean(raw, out, kind):
    """Trims the silence at both ends, filters rumble and hiss, evens the loudness (a limiter keeps the peaks
    2 dB under full scale: loudness alone let short, punchy clips clip), mono OGG."""
    top = 10000 if kind == 'attack' else 7500
    trim = 'silenceremove=start_periods=1:start_threshold=-50dB'
    # The second trim runs on the reversed clip; the short fade there is a fade-out at the end.
    chain = (f'{trim},areverse,{trim},afade=t=in:d=0.03,areverse,highpass=f=70,lowpass=f={top},'
             f'loudnorm=I={LOUDNESS[kind]}:TP=-1,aresample=44100,alimiter=limit=0.8:level=false')
    subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', '-i', raw, '-af', chain, '-ac', '1',
                    '-c:a', 'libvorbis', '-q:a', '4', out], check=True)


def preview(creature, folder):
    """The five sounds one after the other, half a second apart, for listening (MP3)."""
    parts = [f'{ASSETS}/sounds/entity/{creature}/{kind}.ogg' for kind in KINDS]
    inputs = [arg for p in parts for arg in ('-i', p)]
    pads = ''.join(f'[{i}]apad=pad_dur=0.5[a{i}];' for i in range(len(parts)))
    mix = ''.join(f'[a{i}]' for i in range(len(parts))) + f'concat=n={len(parts)}:v=0:a=1'
    subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', *inputs, '-filter_complex', pads + mix,
                    '-c:a', 'libmp3lame', '-q:a', '3', f'{folder}/{creature}.mp3'], check=True)


def main(names):
    with open(f'{ASSETS}/sounds.json') as f:
        events = json.load(f)
    for creature in names:
        spec = CREATURES[creature]
        os.makedirs(f'{RAW}/{creature}', exist_ok=True)
        os.makedirs(f'{ASSETS}/sounds/entity/{creature}', exist_ok=True)
        for kind in KINDS:
            raw = f'{RAW}/{creature}/{kind}.mp3'
            if not os.path.exists(raw):
                style = STYLE_ATTACK if kind == 'attack' else STYLE
                cost = generate(f'{spec[kind]}. {style}', spec['lengths'].get(kind, LENGTH[kind]), raw)
                print(creature, kind, 'cost', cost)
            clean(raw, f'{ASSETS}/sounds/entity/{creature}/{kind}.ogg', kind)
            key = f'entity.{creature}.{kind}'
            events[key] = {'sounds': [{'name': f'abysse:entity/{creature}/{kind}'}],
                           'subtitle': f'subtitles.abysse.{key}'}
        if os.environ.get('ABYSSE_PREVIEW'):
            preview(creature, os.environ['ABYSSE_PREVIEW'])
    with open(f'{ASSETS}/sounds.json', 'w') as f:
        json.dump(events, f, indent=2, ensure_ascii=False)
        f.write('\n')


if __name__ == '__main__':
    main(sys.argv[1:] or list(CREATURES))
