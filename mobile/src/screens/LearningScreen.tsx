import React from 'react';
import { View, Text, StyleSheet } from 'react-native';

export function LearningScreen() {
  return (
    <View style={styles.container}>
      <Text style={styles.title}>图文联想学习</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  title: {
    fontSize: 20,
  },
});
