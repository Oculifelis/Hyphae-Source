package dev.oculifelis.hyphae;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

/** The nodes whose roots stand in one chunk. Immutable; every change stores a new value so the chunk is saved. */
public record Web(Map<Long, Node> nodes) {
    public static final Web EMPTY = new Web(Map.of());

    /**
     * One tree in the web. born orders trees by age (the oldest is mother when the old one falls).
     * links are root positions of linked trees, in this chunk or another. trunk is the most logs ever found standing
     * on the root of a tree Complicated Trees does not track (0 when not yet measured). mating is the tree's mating type
     * and strain the fungus it carries, set by a fusion (empty while it carries the wild strain it started with).
     * fed is the vigour feeding gave it, as it stood at game time fedAt; it wears off by the day.
     */
    public record Node(long root, float vigour, long born, boolean mother, List<Long> links, int trunk,
                       Optional<Identifier> mating, Optional<Identifier> strain, float fed, long fedAt) {
        public static final Codec<Node> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("root").forGetter(Node::root),
                Codec.FLOAT.fieldOf("vigour").forGetter(Node::vigour),
                Codec.LONG.fieldOf("born").forGetter(Node::born),
                Codec.BOOL.optionalFieldOf("mother", false).forGetter(Node::mother),
                Codec.LONG.listOf().optionalFieldOf("links", List.of()).forGetter(Node::links),
                Codec.INT.optionalFieldOf("trunk", 0).forGetter(Node::trunk),
                Identifier.CODEC.optionalFieldOf("mating").forGetter(Node::mating),
                Identifier.CODEC.optionalFieldOf("strain").forGetter(Node::strain),
                Codec.FLOAT.optionalFieldOf("fed", 0f).forGetter(Node::fed),
                Codec.LONG.optionalFieldOf("fed_at", 0L).forGetter(Node::fedAt)
        ).apply(i, Node::new));

        public Node {
            links = List.copyOf(links);
        }

        public Node(long root, float vigour, long born, boolean mother, List<Long> links, int trunk) {
            this(root, vigour, born, mother, links, trunk, Optional.empty(), Optional.empty(), 0f, 0L);
        }

        public Node(long root, float vigour, long born, boolean mother, List<Long> links) {
            this(root, vigour, born, mother, links, 0);
        }

        public Node withVigour(float v) {
            return new Node(root, v, born, mother, links, trunk, mating, strain, fed, fedAt);
        }

        public Node withMother(boolean m) {
            return new Node(root, vigour, born, m, links, trunk, mating, strain, fed, fedAt);
        }

        public Node withLinks(List<Long> l) {
            return new Node(root, vigour, born, mother, l, trunk, mating, strain, fed, fedAt);
        }

        public Node withTrunk(int t) {
            return new Node(root, vigour, born, mother, links, t, mating, strain, fed, fedAt);
        }

        public Node withMating(Optional<Identifier> m) {
            return new Node(root, vigour, born, mother, links, trunk, m, strain, fed, fedAt);
        }

        public Node withFed(float f, long at) {
            return new Node(root, vigour, born, mother, links, trunk, mating, strain, f, at);
        }

        public Node withStrain(Optional<Identifier> s) {
            return new Node(root, vigour, born, mother, links, trunk, mating, s, fed, fedAt);
        }
    }

    public static final Codec<Web> CODEC = Node.CODEC.listOf().xmap(
            list -> {
                Map<Long, Node> map = new LinkedHashMap<>();
                for (Node n : list) map.put(n.root(), n);
                return new Web(map);
            },
            web -> List.copyOf(web.nodes().values()));

    public Web {
        nodes = Collections.unmodifiableMap(new LinkedHashMap<>(nodes));
    }

    public Web with(Node node) {
        Map<Long, Node> map = new LinkedHashMap<>(nodes);
        map.put(node.root(), node);
        return new Web(map);
    }

    public Web without(long root) {
        Map<Long, Node> map = new LinkedHashMap<>(nodes);
        map.remove(root);
        return new Web(map);
    }

    public Web update(long root, UnaryOperator<Node> change) {
        Node n = nodes.get(root);
        return n == null ? this : with(change.apply(n));
    }
}
