package trie

import (
	"encoding/binary"
	"fmt"
	"os"
	"strings"

	"golang.org/x/sys/unix"
)

const (
	trieMagic   = 0x54524945 // "TRIE" in hex
	trieVersion = 2
	headerSize  = 16
)

// First byte of a node: what the list says about the domain that ends there.
// Engines older than nodeAllowed read any non-zero value as blocked.
const (
	nodePlain   = 0
	nodeBlocked = 1
	nodeAllowed = 2
)

// MmapTrie represents a read-only memory-mapped DomainTrie.
type MmapTrie struct {
	file   *os.File
	buffer []byte
	limit  int
}

// LoadMmapTrie opens a file and memory-maps its contents.
func LoadMmapTrie(path string) (*MmapTrie, error) {
	if path == "" {
		return nil, fmt.Errorf("empty path")
	}

	f, err := os.Open(path)
	if err != nil {
		return nil, fmt.Errorf("failed to open trie file: %w", err)
	}

	stat, err := f.Stat()
	if err != nil {
		f.Close()
		return nil, fmt.Errorf("failed to stat trie file: %w", err)
	}

	size := stat.Size()
	if size < headerSize {
		f.Close()
		return nil, fmt.Errorf("file too small to be a valid trie")
	}

	// Memory map the file (Read Only)
	data, err := unix.Mmap(int(f.Fd()), 0, int(size), unix.PROT_READ, unix.MAP_SHARED)
	if err != nil {
		f.Close()
		return nil, fmt.Errorf("mmap failed: %w", err)
	}

	magic := binary.BigEndian.Uint32(data[0:4])
	if magic != trieMagic {
		unix.Munmap(data)
		f.Close()
		return nil, fmt.Errorf("invalid trie magic: expected %X, got %X", trieMagic, magic)
	}

	version := binary.BigEndian.Uint32(data[4:8])
	if version != trieVersion {
		unix.Munmap(data)
		f.Close()
		return nil, fmt.Errorf("invalid trie version: expected %d, got %d", trieVersion, version)
	}

	return &MmapTrie{
		file:   f,
		buffer: data,
		limit:  int(size),
	}, nil
}

// Close unmaps the memory and closes the file.
func (m *MmapTrie) Close() {
	if m.buffer != nil {
		unix.Munmap(m.buffer)
		m.buffer = nil
	}
	if m.file != nil {
		m.file.Close()
		m.file = nil
	}
}

// ContainsOrParent reports whether the list blocks domain: the domain, a parent
// or a matching wildcard is on it, and no exception covers the domain.
func (m *MmapTrie) ContainsOrParent(domain string) bool {
	blocked, allowed := m.lookup(domain)
	return blocked && !allowed
}

// Allows reports whether an exception on the list covers domain.
func (m *MmapTrie) Allows(domain string) bool {
	_, allowed := m.lookup(domain)
	return allowed
}

func (m *MmapTrie) lookup(domain string) (blocked, allowed bool) {
	if m.buffer == nil {
		return false, false
	}
	labels := strings.Split(domain, ".")
	return m.lookupBelow(headerSize, labels, len(labels)-1)
}

// lookupBelow follows the exact and the wildcard child for each label. It keeps
// going below a blocked node, since an exception deeper down overrides it.
func (m *MmapTrie) lookupBelow(nodeOffset int, labels []string, index int) (blocked, allowed bool) {
	if index < 0 || nodeOffset < 0 || nodeOffset >= m.limit {
		return false, false
	}
	for _, label := range [2]string{labels[index], "*"} {
		child := m.findChildOffset(nodeOffset, label)
		if child == -1 {
			continue
		}
		switch m.buffer[child] {
		case nodePlain:
		case nodeAllowed:
			return false, true
		default:
			blocked = true
		}
		childBlocked, childAllowed := m.lookupBelow(child, labels, index-1)
		if childAllowed {
			return false, true
		}
		blocked = blocked || childBlocked
	}
	return blocked, false
}

func (m *MmapTrie) findChildOffset(nodeOffset int, targetLabel string) int {
	if nodeOffset < 0 || nodeOffset+5 > m.limit {
		return -1
	}

	targetBytes := []byte(targetLabel)
	targetLen := len(targetBytes)

	pos := nodeOffset + 1 // skip the node kind byte

	// BigEndian: read uint32 (4 bytes) for child count
	childCount := int(binary.BigEndian.Uint32(m.buffer[pos : pos+4]))
	pos += 4

	for c := 0; c < childCount; c++ {
		if pos+2 > m.limit {
			return -1 // buffer too short
		}
		labelLen := int(binary.BigEndian.Uint16(m.buffer[pos : pos+2]))
		pos += 2

		if pos+labelLen+4 > m.limit {
			return -1 // corrupted data
		}

		if labelLen == targetLen {
			match := true
			for b := 0; b < labelLen; b++ {
				if m.buffer[pos+b] != targetBytes[b] {
					match = false
					break
				}
			}
			if match {
				childOffset := int(binary.BigEndian.Uint32(m.buffer[pos+labelLen : pos+labelLen+4]))
				if childOffset < headerSize || childOffset >= m.limit {
					// Invalid offset
					return -1
				}
				return childOffset
			}
		}

		pos += labelLen + 4 // skip label bytes + child offset
	}

	return -1 // label not found
}
