const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const {performance} = require('node:perf_hooks');
const {test, before} = require('node:test');
const fixture = require('./fixtures/greatsword-rig.json');

const root = path.resolve(__dirname, '..');
let THREE, JSZip;

before(async () => {
    const asar = process.env.BLOCKBENCH_ASAR || path.join(process.env.LOCALAPPDATA, 'Programs', 'Blockbench', 'resources', 'app.asar');
    const archive = fs.readFileSync(asar);
    const header = JSON.parse(archive.subarray(16, 16 + archive.readUInt32LE(12)));
    const entry = header.files.dist.files['bundle.js.map'];
    const start = 8 + archive.readUInt32LE(4) + Number(entry.offset);
    const sourceMap = JSON.parse(archive.subarray(start, start + entry.size));
    const sources = new Map(sourceMap.sources.map((name, i) => [name, sourceMap.sourcesContent[i]]));
    const threeSource = sources.get('../node_modules/three/build/three.module.js');
    THREE = await import('data:text/javascript;base64,' + Buffer.from(threeSource).toString('base64'));

    const cache = new Map();
    function load(id) {
        if (!sources.has(id)) throw new Error('Missing source: ' + id);
        if (cache.has(id)) return cache.get(id).exports;
        const module = {exports: {}};
        cache.set(id, module);
        const resolve = name => {
            if (name === 'pako') return load('../node_modules/pako/index.js');
            if (name === 'readable-stream') return require('node:stream');
            if (name === 'setimmediate') return {};
            if (name === 'lie') return Promise;
            if (name.startsWith('.')) {
                const target = path.posix.normalize(path.posix.join(path.posix.dirname(id), name));
                for (const candidate of [target, target + '.js', target + '/index.js']) {
                    if (sources.has(candidate)) return load(candidate);
                }
            }
            return require(name);
        };
        new Function('module', 'exports', 'require', sources.get(id))(module, module.exports, resolve);
        return module.exports;
    }
    JSZip = load('../node_modules/jszip/lib/index.js');
});

function near(actual, expected, tolerance = 1e-7) {
    assert.equal(actual.length, expected.length);
    actual.forEach((value, i) => assert.ok(Math.abs(value - expected[i]) < tolerance, value + ' != ' + expected[i]));
}

function harness({duration = 0.021, badSample = false, scale = false, duplicate = false, cameraMissing = false, cameraAngle = Math.PI / 2, armMissing = false, armCubeAnimation = false, armScale = false, sockets = false, socketMotion = false} = {}) {
    const scene = new THREE.Object3D();
    const parent = new THREE.Object3D();
    const weaponMesh = new THREE.Object3D();
    const cameraMesh = new THREE.Object3D();
    scene.add(parent, cameraMesh);
    parent.add(weaponMesh);
    weaponMesh.rotation.z = Math.PI / 4;
    cameraMesh.position.set(4, 8, 12);
    cameraMesh.rotation.y = Math.PI / 2;
    const camera = {name: 'fp_camera', type: 'camera', mesh: cameraMesh, fov: 70, linked_preview: 'main', preview_controller: {updateGeometry() {}}};
    const tex = {getUVWidth: () => 32, getUVHeight: () => 32};
    const cubes = fixture.cubes.map((c, i) => {
        const mesh = new THREE.Object3D();
        weaponMesh.add(mesh);
        return {name: 'cube' + i, type: 'cube', from: c.from, to: c.to, rotation: c.rotation || [0, 0, 0], inflate: 0, stretch: [1, 1, 1], mesh, faces: {south: {uv: c.south, rotation: c.faceRotation || 0, getTexture: () => tex}}};
    });
    const bladeNodes = sockets ? [
        {uuid: 'socket-base', name: 'blade_base', type: 'locator', position: [14, -4, 2]},
        {uuid: 'socket-tip', name: 'blade_tip', type: 'null_object', position: [14, 14, 2], ik_target: ''}
    ] : [];
    for (const node of bladeNodes) {
        node.mesh = node.type === 'null_object' ? new THREE.Sprite() : new THREE.Object3D();
        if (node.type === 'null_object')
            node.mesh.scale.setScalar(0.38);
        node.mesh.position.fromArray(node.position).sub(new THREE.Vector3().fromArray(fixture.weapon.origin));
        weaponMesh.add(node.mesh);
    }
    const socketSamples = [];
    const weapon = {name: 'weapon_mesh', origin: fixture.weapon.origin, mesh: weaponMesh, children: [...cubes, ...bladeNodes]};
    const group = {name: 'weapon', mesh: parent};
    const armGroups = Object.entries(fixture.arms).map(([name, data]) => {
        const mesh = new THREE.Object3D();
        parent.add(mesh);
        mesh.position.fromArray(data.origin).sub(new THREE.Vector3().fromArray(fixture.weapon.origin));
        const cubeMesh = new THREE.Object3D();
        mesh.add(cubeMesh);
        return {name, origin: data.origin, mesh, children: [{name: 'arm_cube', type: 'cube', mesh: cubeMesh,
            from: [...data.from], to: [...data.to], rotation: [0, 0, 0], inflate: 0, stretch: [1, 1, 1]}]};
    });
    const armCubes = armGroups.flatMap(arm => arm.children);
    const groups = [group, weapon, ...armGroups.filter(arm => !armMissing || arm.name !== 'left_arm')];
    const elements = [...(cameraMissing ? [] : [camera]), ...cubes, ...armCubes, ...bladeNodes];
    const nodes = [group, weapon, camera, ...cubes, ...armGroups, ...armCubes, ...bladeNodes];
    for (const node of nodes) {
        node.mesh.fix_position = node.mesh.position.clone();
        node.mesh.fix_rotation = node.mesh.rotation.clone();
    }
    const animations = [{uuid: 'a', name: 'idle', playing: 'locked', getMaxLength: () => 0, animators: {}}, {uuid: 'b', name: duplicate ? 'idle' : 'attack_01', playing: true, getMaxLength: () => duration, animators: {}}];
    const timeline = {time: 0.4, playing: true, last_frame_timecode: 0, animators: []};
    const animation = {all: animations, selected: animations[1]};
    const parser = {context: {animation: animations[0]}};
    const originalValues = {position: [1, 2, 3]};
    let bakedSamples = 0;
    const sampleTimes = [];
    const animator = {MolangParser: parser, _last_values: originalValues,
        showDefaultPose() {
            for (const node of nodes) {
                node.mesh.position.copy(node.mesh.fix_position);
                node.mesh.rotation.copy(node.mesh.fix_rotation);
                if (node.type !== 'null_object')
                    node.mesh.scale.set(1, 1, 1);
            }
        },
        stackAnimations(clips, inLoop, blends, options) {
            bakedSamples++;
            sampleTimes.push(timeline.time);
            assert.equal(clips.length, 1);
            assert.equal(options.effects, false);
            assert.equal(camera.linked_preview, '');
            const clip = clips[0];
            // Blockbench 5.2.3 skips animation nodes once Timeline.time exceeds the declared length.
            if (clip.loop === 'once' && clip.length && timeline.time > clip.length) {
                scene.updateMatrixWorld(true);
                return;
            }
            clip.animators.temp = {uuid: 'temp'};
            parser.context.animation = clip;
            this._last_values.position = [0, 0, 0];
            parent.position.set(4, 8, 12);
            parent.rotation.y = Math.PI / 2;
            if (clip.uuid === 'b') {
                const p = timeline.time / duration;
                cameraMesh.position.x += 16 * p;
                cameraMesh.rotation.z = cameraAngle * p;
                cameraMesh.fov = 70 + 5 * p;
                armGroups[0].mesh.rotation.z = Math.PI / 2 * p;
                armGroups[1].mesh.rotation.x = Math.PI / 4 * p;
                if (armCubeAnimation && p > 0) armCubes[0].mesh.position.x = 1;
                if (armScale && p > 0) armGroups[1].mesh.scale.y = 2;
                if (scale && p > 0) weaponMesh.scale.set(2, 1, 1);
                if (badSample && p > 0) cameraMesh.position.x = NaN;
                if (socketMotion && p > 0) bladeNodes[1].mesh.position.y += 1;
            }
            scene.updateMatrixWorld(true);
            if (sockets)
                socketSamples.push(bladeNodes.map(node =>
                    cameraMesh.worldToLocal(node.mesh.getWorldPosition(new THREE.Vector3())).divideScalar(16).toArray()));
        }
    };
    parent.position.set(3, 4, 5);
    cameraMesh.fov = 111;
    scene.updateMatrixWorld(true);
    const output = [], messages = [];
    let plugin, action, dialog;
    const sandbox = {THREE, JSZip, performance, console: {error() {}}, Project: {name: 'greatsword', texture_width: 16, texture_height: 16}, Modes: {animate: true},
        BBPlugin: {register(id, options) {plugin = options;}},
        Action: class {constructor(id, cfg) {if (id === 'export_cleave_animation') action = this; Object.assign(this, cfg);} delete() {}},
        MenuBar: {addAction() {}}, Dialog: class {constructor(idOrOptions, options) {dialog = options || idOrOptions;} show() {}},
        Blockbench: {export(options) {output.push(options);}, showMessageBox(options) {messages.push(options.message);}, showQuickMessage() {}},
        Group: {all: groups}, Outliner: {elements}, OutlinerElement: {types: {camera: function CameraElement() {}}},
        Animation: animation, Animator: animator, Timeline: timeline, Canvas: {scene}
    };
    vm.runInNewContext(fs.readFileSync(path.join(root, 'cleave_exporter.js'), 'utf8'), sandbox);
    plugin.onload();
    async function run(choice = 'b') {
        action.click();
        if (dialog) await dialog.onConfirm({animation: choice});
        for (let i = 0; i < 100 && !output.length && !messages.length; i++) await new Promise(resolve => setTimeout(resolve, 10));
        return {output, messages};
    }
    return {run, animations, animation, timeline, parent, camera, cameraMesh, parser, animator, originalValues, cubes, armGroups, armCubes, weapon, bladeNodes, elements, socketSamples, sampleTimes,
        get bakedSamples() { return bakedSamples; }};
}

function conversionHarness({leftGlobal = false, blendWeight = ''} = {}) {
    const scene = new THREE.Object3D();
    function group(name, parent, angles) {
        const mesh = new THREE.Object3D();
        (parent === 'root' ? scene : parent.mesh).add(mesh);
        mesh.rotation.set(...angles.map(value => value * Math.PI / 180), 'XYZ');
        mesh.fix_rotation = mesh.rotation.clone();
        mesh.fix_position = mesh.position.clone();
        return {uuid: name, name, parent, mesh};
    }
    const weapon = group('weapon', 'root', [0, 0, 0]);
    const right = group('right_arm', weapon, [15, 5, -20]);
    const left = group('left_arm', weapon, [5, 25, 30]);
    right.mesh.fix_position.set(0, -2, 0);
    left.mesh.fix_position.set(0, -6, 0);
    const groups = [weapon, right, left];
    const toPoint = values => Object.fromEntries(['x', 'y', 'z'].map((axis, i) => [axis, String(values[i])]));
    function keyframe(time, values, interpolation = 'bezier') {
        return {time, interpolation, data_points: [toPoint(values)], extend(data) {
            this.data_points = data.data_points;
            if (data.interpolation) this.interpolation = data.interpolation;
        }};
    }
    function bone(keys, quaternion = false, global = false) {
        return {rotation: keys, position: [keyframe(0, [1, 2, 3])], scale: [], muted: {rotation: false},
            rotation_global: global, quaternion_interpolation: quaternion,
            addKeyframe(data) {
                const key = keyframe(data.time, [0, 0, 0], data.interpolation);
                key.extend(data);
                this.rotation.push(key);
                return key;
            }};
    }
    const clip = {uuid: 'clip', name: 'attack_01', length: 1, loop: 'once', blend_weight: blendWeight,
        getMaxLength: () => 1, animators: {
            weapon: bone([keyframe(0, [15, 0, 10]), keyframe(0.25, [40, 80, 10]), keyframe(0.75, [50, 150, 20]), keyframe(1, [10, 180, -20])]),
            right_arm: bone([keyframe(0, [15, 10, 5]), keyframe(0.5, [35, 20, -25]), keyframe(1, [55, -15, 20])]),
            left_arm: bone([keyframe(0, [20, 30, -15]), keyframe(1, [-25, 20, 35])], true, leftGlobal)
        }, getBoneAnimator(node) { return this.animators[node.uuid] ||= bone([]); }};
    const playing = {uuid: 'other', name: 'other', animators: {}, playing: 'locked', length: 1, loop: 'once',
        getMaxLength: () => 1, getBoneAnimator: clip.getBoneAnimator};
    const Animation = {selected: clip, all: [clip, playing]};
    const Timeline = {time: 0.37, playing: false, animators: [], selected_animator: clip.animators.right_arm,
        selected: [clip.animators.right_arm.rotation[1]]};
    function angleValues(key) {return ['x', 'y', 'z'].map(axis => Number(key.data_points[0][axis]) * Math.PI / 180);}
    function applyRotation(node, animation, time) {
        const track = animation.getBoneAnimator(node);
        const keys = [...track.rotation].sort((a, b) => a.time - b.time);
        if (keys.length) {
            const before = keys.filter(key => key.time <= time).at(-1) || keys[0];
            const after = keys.find(key => key.time >= time) || keys.at(-1);
            const alpha = before === after ? 0 : (time - before.time) / (after.time - before.time);
            const fix = node.mesh.fix_rotation;
            if (track.quaternion_interpolation) {
                const fixed = key => new THREE.Quaternion().setFromEuler(fix)
                    .multiply(new THREE.Quaternion().setFromEuler(new THREE.Euler(...angleValues(key), 'XYZ')));
                node.mesh.quaternion.copy(fixed(before).slerp(fixed(after), alpha));
            } else {
                const a = angleValues(before), b = angleValues(after);
                node.mesh.rotation.set(fix.x + a[0] + (b[0] - a[0]) * alpha,
                    fix.y + a[1] + (b[1] - a[1]) * alpha, fix.z + a[2] + (b[2] - a[2]) * alpha, 'XYZ');
            }
        }
        if (track.rotation_global)
            node.mesh.quaternion.premultiply(node.mesh.parent.getWorldQuaternion(new THREE.Quaternion()).invert());
    }
    const Animator = {MolangParser: {context: {}}, _last_values: {},
        showDefaultPose() {
            for (const node of groups) {
                node.mesh.position.copy(node.mesh.fix_position);
                node.mesh.rotation.copy(node.mesh.fix_rotation);
            }
        },
        stackAnimations([animation]) {
            for (const node of groups)
                applyRotation(node, animation, Timeline.time);
            scene.updateMatrixWorld(true);
        },
        preview() {}};
    function sample(time) {
        const saved = Timeline.time;
        Timeline.time = time;
        Animator.showDefaultPose();
        Animator.stackAnimations([clip]);
        const result = [right, left].map(node => node.mesh.getWorldQuaternion(new THREE.Quaternion()));
        Timeline.time = saved;
        return result;
    }
    const undo = [];
    const messages = [];
    const actions = new Map();
    let dialog, plugin;
    const sandbox = {THREE, performance, console: {error() {}}, Group: {all: groups}, Outliner: {elements: []}, Animation, Timeline, Animator,
        Canvas: {scene}, Project: {}, Modes: {animate: true}, Format: {euler_order: 'XYZ', per_animator_rotation_interpolation: true},
        Undo: {initEdit(aspects) {undo.push(['init', aspects]);}, finishEdit(label) {undo.push(['finish', label]);},
            cancelEdit(revert) {undo.push(['cancel', revert]);}},
        TickUpdates: {}, BBPlugin: {register(id, options) {plugin = options;}},
        MenuBar: {addAction() {}}, Action: class {constructor(id, cfg) {actions.set(id, cfg);} delete() {}},
        Dialog: class {constructor(id, cfg) {dialog = cfg;} show() {}},
        Blockbench: {showMessageBox(options) {messages.push(options.message);}, showQuickMessage() {}}};
    vm.runInNewContext(fs.readFileSync(path.join(root, 'cleave_exporter.js'), 'utf8'), sandbox);
    plugin.onload();
    function convert(scope = 'selected', includeGlobal = false) {
        actions.get('cleave_convert_arm_rotations').click();
        dialog.onConfirm({scope, includeGlobal});
    }
    return {clip, playing, Timeline, sample, convert, messages, undo};
}

test('convert local arm rotations at existing arm and ancestor key times, preserving sampled world poses and undo', () => {
    const h = conversionHarness();
    const times = [0, 0.25, 0.5, 0.75, 1];
    const before = times.map(time => h.sample(time));
    const right = h.clip.animators.right_arm;
    const left = h.clip.animators.left_arm;
    const oldKey = right.rotation[1];
    const positionKeys = right.position;
    h.convert();
    assert.deepEqual(h.messages, []);
    assert.equal(right.rotation_global, true);
    assert.equal(left.rotation_global, true);
    assert.deepEqual(right.rotation.map(key => key.time).sort((a, b) => a-b), times);
    assert.deepEqual(left.rotation.map(key => key.time).sort((a, b) => a-b), [0, 0.25, 0.75, 1]);
    assert.ok(right.rotation.includes(oldKey));
    assert.equal(right.position, positionKeys);
    assert.equal(left.quaternion_interpolation, true);
    assert.equal(h.Timeline.time, 0.37);
    assert.equal(h.playing.playing, 'locked');
    assert.deepEqual(h.undo.map(entry => entry[0]), ['init', 'finish']);
    for (const [i, time] of times.entries()) {
        const after = h.sample(time);
        assert.ok(Math.abs(before[i][0].dot(after[0])) > 1 - 1e-9);
        if (time !== 0.5)
            assert.ok(Math.abs(before[i][1].dot(after[1])) > 1 - 1e-9);
    }
});

test('conversion leaves already-global arms untouched and rejects weighted clips before edits', () => {
    const h = conversionHarness({leftGlobal: true});
    const left = h.clip.animators.left_arm;
    const original = left.rotation.map(key => ({...key.data_points[0]}));
    h.convert();
    assert.deepEqual(h.messages, []);
    assert.equal(left.rotation.length, 2);
    assert.deepEqual(left.rotation.map(key => key.data_points[0]), original);
    const weighted = conversionHarness({blendWeight: '0.5'});
    weighted.convert();
    assert.match(weighted.messages[0], /blend weight/i);
    assert.equal(weighted.undo.length, 0);
    assert.equal(weighted.clip.animators.right_arm.rotation_global, false);
});

test('convert all animations in one undo edit without changing the selected clip or playback locks', () => {
    const h = conversionHarness();
    h.convert('all');
    assert.deepEqual(h.messages, []);
    assert.equal(h.clip.animators.right_arm.rotation_global, true);
    assert.equal(h.playing.animators.right_arm.rotation_global, true);
    assert.equal(h.playing.animators.left_arm.rotation_global, true);
    assert.deepEqual(h.playing.animators.right_arm.rotation.map(key => key.time), [0, 1]);
    assert.equal(h.undo[0][1].animations.length, 2);
    assert.deepEqual(h.undo.map(entry => entry[0]), ['init', 'finish']);
    assert.equal(h.playing.playing, 'locked');
    assert.equal(h.Timeline.time, 0.37);
});

test('current frame conversion preserves the playhead pose and edits only one rotation key per arm', () => {
    const h = conversionHarness();
    h.Timeline.time = 0.5;
    const right = h.clip.animators.right_arm;
    const left = h.clip.animators.left_arm;
    const untouched = [right.rotation[0], right.rotation[2], ...left.rotation];
    const previousValues = untouched.map(key => structuredClone(key.data_points));
    const previousInterpolations = untouched.map(key => key.interpolation);
    const currentKey = right.rotation[1];
    const currentInterpolation = currentKey.interpolation;
    const before = h.sample(0.5);

    h.convert('frame');
    assert.deepEqual(h.messages, []);
    assert.equal(right.rotation_global, true);
    assert.equal(left.rotation_global, true);
    assert.deepEqual(right.rotation.map(key => key.time).sort((a, b) => a - b), [0, 0.5, 1]);
    assert.deepEqual(left.rotation.map(key => key.time).sort((a, b) => a - b), [0, 0.5, 1]);
    assert.ok(right.rotation.includes(currentKey));
    assert.equal(currentKey.interpolation, currentInterpolation);
    assert.deepEqual(untouched.map(key => key.data_points), previousValues);
    assert.deepEqual(untouched.map(key => key.interpolation), previousInterpolations);
    assert.equal(h.Timeline.time, 0.5);
    const after = h.sample(0.5);
    for (let i = 0; i < before.length; i++)
        assert.ok(Math.abs(before[i].dot(after[i])) > 1 - 1e-9);
    assert.deepEqual(h.undo.map(entry => entry[0]), ['init', 'finish']);
});

test('current frame conversion rejects a playhead beyond the clip without editing keys', () => {
    const h = conversionHarness();
    h.Timeline.time = 2;
    h.convert('frame');
    assert.match(h.messages[0], /current frame.*outside/i);
    assert.equal(h.clip.animators.right_arm.rotation_global, false);
    assert.equal(h.undo.length, 0);
});

test('current frame conversion can migrate still-local keys in an already-global rotation track', () => {
    const h = conversionHarness();
    const right = h.clip.animators.right_arm;
    const left = h.clip.animators.left_arm;
    const originalPoses = [h.sample(0), h.sample(1)];
    right.rotation_global = true;
    left.rotation_global = true;

    for (const [i, time] of [0, 1].entries()) {
        h.Timeline.time = time;
        h.convert('frame', true);
        assert.deepEqual(h.messages, []);
        assert.equal(right.rotation_global, true);
        assert.equal(left.rotation_global, true);
        const after = h.sample(time);
        for (let arm = 0; arm < after.length; arm++)
            assert.ok(Math.abs(originalPoses[i][arm].dot(after[arm])) > 1 - 1e-9);
    }
    assert.deepEqual(right.rotation.map(key => key.time), [0, 0.5, 1]);
    assert.deepEqual(left.rotation.map(key => key.time), [0, 1]);
});

test('failed sampling restores the global flags before making any edits', () => {
    const h = conversionHarness({leftGlobal: true});
    h.clip.animators.right_arm.rotation_global = true;
    h.clip.animators.right_arm.rotation[0].data_points[0].x = 'invalid';
    h.Timeline.time = 0;
    h.convert('frame', true);
    assert.match(h.messages[0], /non-finite transform/);
    assert.equal(h.clip.animators.right_arm.rotation_global, true);
    assert.equal(h.clip.animators.left_arm.rotation_global, true);
    assert.equal(h.undo.length, 0);
});

test('uniform endpoints, center position, and independent camera transforms', async () => {
    const h = harness();
    const {output, messages} = await h.run();
    assert.deepEqual(messages, []);
    const clip = JSON.parse(output[0].content);
    assert.equal(clip.duration, 0.021);
    assert.equal(clip.frames.length, 3);
    assert.equal(clip.blade, null);
    near(clip.frames[0].position, [0, Math.sqrt(2) * 9.5 / 16, 1 / 16]);
    near(clip.frames[0].rotation, [0, 0, Math.sin(Math.PI / 8), Math.cos(Math.PI / 8)]);
    near(clip.frames[0].cameraPosition, [0, 0, 0]);
    near(clip.frames[0].cameraRotation, [0, 0, 0, 1]);
    assert.equal(clip.frames[1].cameraFovOffset, 2.5);
    near(clip.frames[2].cameraPosition, [0, 0, 1]);
    near(clip.frames[2].cameraRotation, [0, 0, Math.SQRT1_2, Math.SQRT1_2]);
    near(clip.frames[2].position, [Math.sqrt(2) * 9.5 / 16, 0, -15 / 16]);
    near(clip.frames[2].rotation, [0, 0, -Math.sin(Math.PI / 8), Math.cos(Math.PI / 8)]);
    assert.equal(clip.frames[2].cameraFovOffset, 5);
    assert.equal(h.timeline.time, 0.4);
    assert.equal(h.timeline.playing, true);
    assert.equal(h.animation.selected, h.animations[1]);
    assert.equal(h.animations[0].playing, 'locked');
    assert.deepEqual(h.animations.map(a => Object.keys(a.animators)), [[], []]);
    near(h.parent.position.toArray(), [3, 4, 5]);
    assert.equal(h.cameraMesh.fov, 111);
    assert.equal(h.camera.linked_preview, 'main');
    assert.equal(h.parser.context.animation, h.animations[0]);
    assert.deepEqual(h.animator._last_values.position, [1, 2, 3]);
});

test('fractional clip duration samples the exact terminal pose in Play Once mode instead of the default pose', async () => {
    const duration = 25 / 60;
    const h = harness({duration});
    h.animations[1].name = 'guard_enter';
    h.animations[1].loop = 'once';
    h.animations[1].length = duration;
    const {output, messages} = await h.run();
    assert.deepEqual(messages, []);
    const clip = JSON.parse(output[0].content);
    assert.equal(clip.duration, duration);
    assert.equal(clip.frames.length, 26);
    assert.equal(h.sampleTimes.at(-1), duration);
    assert.ok(h.sampleTimes.every(time => time >= 0 && time <= duration));
    const last = clip.frames.at(-1);
    near(last.position, [Math.sqrt(2) * 9.5 / 16, 0, -15 / 16]);
    near(last.rotation, [0, 0, -Math.sin(Math.PI / 8), Math.cos(Math.PI / 8)]);
    near(last.rightArm.position, [-2 / 16, -4 / 16, -1]);
    assert.equal(last.cameraFovOffset, 5);
    assert.equal(h.animations[1].loop, 'once');
    assert.equal(h.timeline.time, 0.4);
});

test('both arms use their cube centers and independently animated group rotations in camera space', async () => {
    const h = harness();
    const {output, messages} = await h.run();
    assert.deepEqual(messages, []);
    const {frames} = JSON.parse(output[0].content);
    near(frames[0].rightArm.position, [0, -6 / 16, 0]);
    near(frames[0].leftArm.position, [0, -10.2426 / 16, 0]);
    near(frames[0].rightArm.rotation, [0, 0, 0, 1]);
    near(frames[0].leftArm.rotation, [0, 0, 0, 1]);
    near(frames[2].rightArm.position, [-2 / 16, -4 / 16, -1]);
    near(frames[2].rightArm.rotation, [0, 0, 0, 1]);
    near(frames[2].leftArm.position, [(-6.2426 - 2 * Math.SQRT2) / 16, 0, (-16 - 2 * Math.SQRT2) / 16]);
    near(frames[2].leftArm.rotation, [Math.sin(Math.PI / 8) * Math.SQRT1_2, -Math.sin(Math.PI / 8) * Math.SQRT1_2,
        -Math.cos(Math.PI / 8) * Math.SQRT1_2, Math.cos(Math.PI / 8) * Math.SQRT1_2]);
    near(h.armGroups[0].mesh.rotation.toArray().slice(0, 3), [0, 0, 0]);
    near(h.armGroups[1].mesh.rotation.toArray().slice(0, 3), [0, 0, 0]);
});

test('blade sockets are stored once relative to the texture center and reconstruct animated positions without extra scaling', async () => {
    const h = harness({sockets: true, duration: 1.375});
    h.animations[1].markers = [
        {name: 'trail_start', time: 0.7083},
        {name: 'sound+hit', time: 0.7917},
        {name: 'trail_end', time: 0.9167}
    ];
    const {output, messages} = await h.run('all');
    assert.deepEqual(messages, []);
    const zip = await JSZip.loadAsync(await output[0].content.arrayBuffer());
    const idle = JSON.parse(await zip.file('idle.json').async('string'));
    const attack = JSON.parse(await zip.file('attack_01.json').async('string'));
    const blade = {base: [-0.125, -0.25, 0], tip: [-0.125, 0.875, 0]};
    assert.deepEqual(idle.blade, blade);
    assert.deepEqual(attack.blade, blade);
    assert.deepEqual(attack.states, [{type: 'trail', start: 0.7083, end: 0.9167}]);
    assert.deepEqual(attack.notifies, [{type: 'sound', time: 0.7917}, {type: 'hit', time: 0.7917}]);
    assert.equal(attack.frames.length, 84);
    near(h.bladeNodes[1].mesh.scale.toArray(), [0.38, 0.38, 0.38]);
    for (const [i, frame] of [...idle.frames, ...attack.frames].entries()) {
        assert.equal(frame.blade, undefined);
        for (const [j, point] of [blade.base, blade.tip].entries()) {
            const reconstructed = new THREE.Vector3().fromArray(point)
                .applyQuaternion(new THREE.Quaternion().fromArray(frame.rotation))
                .add(new THREE.Vector3().fromArray(frame.position));
            near(reconstructed.toArray(), h.socketSamples[i][j]);
        }
    }
});

test('partial, duplicate, incorrectly parented, invalid, or animated blade sockets are rejected', async () => {
    for (const [options, modify, expected] of [
        [{}, h => h.elements.splice(h.elements.indexOf(h.bladeNodes[1]), 1), /blade_tip/],
        [{}, h => h.elements.push({...h.bladeNodes[0]}), /blade_base/],
        [{}, h => h.bladeNodes[0].type = 'cube', /blade_base.*locator or null object/i],
        [{}, h => h.weapon.children.splice(h.weapon.children.indexOf(h.bladeNodes[1]), 1), /blade_tip.*direct child/],
        [{}, h => h.bladeNodes[1].position = [NaN, 14, 2], /blade_tip.*invalid socket/i],
        [{}, h => h.bladeNodes[1].position = [...h.bladeNodes[0].position], /Blade sockets.*different positions/],
        [{}, h => h.bladeNodes[1].ik_target = 'target', /blade_tip.*IK/],
        [{}, h => h.animations[1].animators['socket-tip'] = {uuid: 'socket-tip', keyframes: [{time: 0.5}]}, /blade_tip.*animation/i],
        [{socketMotion: true}, () => {}, /blade_tip.*independent socket animation/i],
        [{}, h => h.weapon.children.push({...h.bladeNodes[0], name: 'extra_locator'}), /extra_locator.*cube/]
    ]) {
        const h = harness({sockets: true, ...options});
        modify(h);
        const {output, messages} = await h.run('all');
        assert.equal(output.length, 0);
        assert.equal(messages.length, 1);
        assert.match(messages[0], expected);
        assert.equal(h.timeline.time, 0.4);
        near(h.bladeNodes[1].mesh.position.toArray(), [7.5, 23.5, 1]);
    }
});

test('batch uses separate JSON files in one ZIP; idle does not inherit stale FOV', async () => {
    const h = harness({duration: 2});
    h.animations[1].markers = [{name: 'sound', time: 0.45}, {name: 'hm:hit', time: 0.6}];
    h.animations.reverse();
    const {output, messages} = await h.run('all');
    assert.deepEqual(messages, []);
    assert.equal(output.length, 1);
    assert.equal(output[0].savetype, 'zip');
    const zip = await JSZip.loadAsync(await output[0].content.arrayBuffer());
    assert.deepEqual(Object.keys(zip.files).sort(), ['attack_01.json', 'idle.json']);
    const idle = JSON.parse(await zip.file('idle.json').async('string'));
    assert.equal(idle.duration, 0);
    assert.equal(idle.frames.length, 1);
    assert.equal(idle.frames[0].cameraFovOffset, 0);
    assert.deepEqual(idle.notifies, []);
    assert.deepEqual(idle.states, []);
    const attack = JSON.parse(await zip.file('attack_01.json').async('string'));
    assert.equal(attack.frames.length, 121);
    assert.deepEqual(attack.notifies, [{type: 'sound', time: 0.45}, {type: 'hit', time: 0.6}]);
    assert.deepEqual(attack.states, []);
    for (const clip of [idle, attack])
        for (const frame of clip.frames)
            for (const arm of [frame.rightArm, frame.leftArm]) {
                assert.equal(arm.position.length, 3);
                assert.equal(arm.rotation.length, 4);
            }
});

test('timed markers export single hit notifies and paired trail windows without modifying the marker list', async () => {
    const h = harness({duration: 1.375});
    const markers = [
        {name: 'trail_start', time: 0.9},
        {name: 'sound', time: 0.5},
        {name: 'hit', time: 0.65},
        {name: 'trail_end', time: 0.9},
        {name: 'hm:trail_end', time: 1.1},
        {name: 'trail_start', time: 0.4},
        {name: 'hm:sound', time: 1.375},
        {name: 'sound', time: 0},
        {name: 'reference only', time: 2},
        {name: 'reference + notes', time: 2}
    ];
    h.animations[1].markers = markers;
    const original = structuredClone(markers);
    const {output, messages} = await h.run();
    assert.deepEqual(messages, []);
    const clip = JSON.parse(output[0].content);
    assert.equal(clip.duration, 1.375);
    assert.equal(clip.frames.length, 84);
    assert.deepEqual(clip.notifies, [
        {type: 'sound', time: 0},
        {type: 'sound', time: 0.5},
        {type: 'hit', time: 0.65},
        {type: 'sound', time: 1.375}
    ]);
    assert.deepEqual(clip.states, [
        {type: 'trail', start: 0.4, end: 0.9},
        {type: 'trail', start: 0.9, end: 1.1}
    ]);
    assert.deepEqual(markers, original);
});

test('equip sound markers export the runtime notify type with or without the optional prefix', async () => {
    for (const marker of ['equip_sound', 'cleave:equip_sound', 'hm:equip_sound']) {
        const h = harness({duration: 1});
        h.animations[1].name = 'equip';
        h.animations[1].markers = [{name: marker, time: 0.25}];
        const {output, messages} = await h.run();
        assert.deepEqual(messages, []);
        const clip = JSON.parse(output[0].content);
        assert.equal(clip.frames.length, 61);
        assert.deepEqual(clip.notifies, [{type: 'equip_sound', time: 0.25}]);
        assert.deepEqual(clip.states, []);
    }
});

test('invalid timed markers fail before any clip is baked or exported', async () => {
    for (const [markers, expected] of [
        [[{name: 'hm:unknown', time: 0.1}], /Unknown event.*unknown/],
        [[{name: 'hm:sound+', time: 0.1}], /Unknown event/],
        [[{name: 'sound+unknown', time: 0.1}], /Unknown event.*unknown/],
        [[{name: 'sound', time: 2}], /Invalid event time/],
        [[{name: 'hit', time: 2}], /Invalid event time/],
        [[{name: 'equip_sound', time: 2}], /Invalid event time/],
        [[{name: 'hit_end', time: 0.2}], /hit_end.*use hit/i],
        [[{name: 'hm:hit_start', time: 0.2}], /hit_start.*use hit/i],
        [[{name: 'hit_start', time: 0.5}, {name: 'hit_end', time: 0.9}], /hit_start.*use hit/i],
        [[{name: 'sound+hit_start', time: 0.5}], /hit_start.*use hit/i],
        [[{name: 'trail_end', time: 0.2}], /Missing state start.*trail/],
        [[{name: 'trail_start', time: 0.5}], /Unclosed notify states.*trail/],
        [[{name: 'hm:sound', time: NaN}], /Invalid event time/],
        [[{name: 'hm:sound', time: -0.1}], /Invalid event time/],
        [[{name: 'hm:sound', time: 2}], /Invalid event time/],
        [[{name: 'hm:trail_end', time: 0.2}], /Missing state start.*trail/],
        [[{name: 'hm:trail_start', time: 0.5}], /Unclosed notify states.*trail/],
        [[{name: 'hm:trail_start', time: 0.1}, {name: 'hm:trail_start', time: 0.3}, {name: 'hm:trail_end', time: 0.5}], /Duplicate state start.*trail/],
        [[{name: 'hm:trail_start+trail_end', time: 0.5}], /Missing state start|Invalid state duration/],
        [[{name: 'hm:trail_start', time: 0.5}, {name: 'hm:trail_end', time: 0.5000000001}], /Invalid state duration.*trail/]
    ]) {
        const h = harness({duration: 1.375});
        h.animations[1].markers = markers;
        const {output, messages} = await h.run('all');
        assert.equal(output.length, 0);
        assert.equal(messages.length, 1);
        assert.match(messages[0], /attack_01/);
        assert.match(messages[0], expected);
        assert.equal(h.bakedSamples, 0);
        assert.equal(h.timeline.time, 0.4);
        assert.equal(h.camera.linked_preview, 'main');
    }
});

test('invalid sampled transforms, duplicate names, and missing camera do not export partial files', async () => {
    for (const [options, expected] of [
        [{badSample: true}, /non-finite transform/],
        [{scale: true}, /animated scale/],
        [{duplicate: true}, /Duplicate animation filename/],
        [{cameraMissing: true}, /fp_camera/]
    ]) {
        const h = harness(options);
        const {output, messages} = await h.run('all');
        assert.equal(output.length, 0);
        assert.equal(messages.length, 1);
        assert.match(messages[0], expected);
        assert.equal(h.timeline.time, 0.4);
        assert.equal(h.timeline.playing, true);
        assert.equal(h.camera.linked_preview, 'main');
        assert.equal(h.cameraMesh.fov, 111);
        near(h.parent.position.toArray(), [3, 4, 5]);
        assert.deepEqual(h.animations.map(a => Object.keys(a.animators)), [[], []]);
    }
});

test('UV disagreement must not silently export a wrong visual center', async () => {
    const h = harness();
    h.cubes[0].faces.south.uv = [25, 0, 31, 6];
    const {output, messages} = await h.run();
    assert.equal(output.length, 0);
    assert.equal(messages.length, 1);
    assert.match(messages[0], /inconsistent texture center/);
});

test('arm rig validation rejects missing, malformed, scaled, or independently animated cubes', async () => {
    for (const [options, modify, expected] of [
        [{armMissing: true}, () => {}, /left_arm/],
        [{}, h => h.armCubes[0].to[0] += 1, /right_arm.*4.*12.*4/],
        [{}, h => h.armCubes[0].rotation[2] = 5, /right_arm.*rotation/],
        [{armCubeAnimation: true}, () => {}, /right_arm.*Independent cube animation/i],
        [{armScale: true}, () => {}, /left_arm.*animated scale/]
    ]) {
        const h = harness(options);
        modify(h);
        const {output, messages} = await h.run('all');
        assert.equal(output.length, 0);
        assert.equal(messages.length, 1);
        assert.match(messages[0], expected);
        assert.equal(h.timeline.time, 0.4);
        near(h.armCubes[0].mesh.position.toArray(), [0, 0, 0]);
        near(h.armGroups[1].mesh.scale.toArray(), [1, 1, 1]);
    }
});

test('quaternions keep adjacent samples on the same hemisphere through a full turn', async () => {
    const h = harness({duration: 3, cameraAngle: 2 * Math.PI});
    const {output, messages} = await h.run();
    assert.deepEqual(messages, []);
    const clip = JSON.parse(output[0].content);
    assert.equal(clip.frames.length, 181);
    for (const rotations of [clip.frames.map(frame => frame.rotation), clip.frames.map(frame => frame.cameraRotation),
        clip.frames.map(frame => frame.rightArm.rotation), clip.frames.map(frame => frame.leftArm.rotation)]) {
        for (let i = 0; i < clip.frames.length; i++) {
            const q = rotations[i];
            assert.ok(Math.abs(q.reduce((sum, value) => sum + value * value, 0) - 1) < 1e-7);
            if (i > 0)
                assert.ok(q.reduce((dot, value, j) => dot + value * rotations[i - 1][j], 0) >= 0);
        }
    }
});
